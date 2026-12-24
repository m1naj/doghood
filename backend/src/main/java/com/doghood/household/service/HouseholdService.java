package com.doghood.household.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.household.api.dto.HouseholdInvitationPreviewResponse;
import com.doghood.household.api.dto.HouseholdInvitationRequest;
import com.doghood.household.api.dto.HouseholdInvitationResponse;
import com.doghood.household.api.dto.HouseholdMemberResponse;
import com.doghood.household.api.dto.HouseholdMemberRoleRequest;
import com.doghood.household.api.dto.HouseholdOverviewResponse;
import com.doghood.household.api.dto.SharedHouseholdResponse;
import com.doghood.household.api.exception.HouseholdConflictException;
import com.doghood.household.api.exception.HouseholdMemberNotFoundException;
import com.doghood.household.api.exception.HouseholdValidationException;
import com.doghood.household.api.exception.InvitationConflictException;
import com.doghood.household.api.exception.InvitationEmailMismatchException;
import com.doghood.household.api.exception.InvitationExpiredException;
import com.doghood.household.api.exception.InvitationNotFoundException;
import com.doghood.household.domain.HouseholdInvitation;
import com.doghood.household.domain.HouseholdInvitationStatus;
import com.doghood.household.domain.HouseholdMember;
import com.doghood.household.domain.HouseholdRole;
import com.doghood.household.repo.HouseholdInvitationRepository;
import com.doghood.household.repo.HouseholdMemberRepository;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.identity.service.TokenService;
import com.doghood.notifications.email.EmailOutboxService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Owner-managed family access: invitations by email (delivered through the
 * transactional outbox), member role changes and revocation. Every mutation is
 * scoped by the authenticated owner id, so members cannot manage another
 * household's access.
 */
@Service
public class HouseholdService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final int MAX_EMAIL_LENGTH = 320;
    private static final long MAX_MEMBERS = 20;
    private static final long MAX_PENDING_INVITES = 20;

    private final HouseholdMemberRepository members;
    private final HouseholdInvitationRepository invitations;
    private final AppUserRepository users;
    private final EmailOutboxService emailOutbox;
    private final TokenService tokens;
    private final RateLimitService rateLimits;
    private final Duration inviteTtl;
    private final String inviteUrlBase;

    public HouseholdService(
            HouseholdMemberRepository members,
            HouseholdInvitationRepository invitations,
            AppUserRepository users,
            EmailOutboxService emailOutbox,
            TokenService tokens,
            RateLimitService rateLimits,
            @Value("${doghood.household.invite-ttl:PT168H}") Duration inviteTtl,
            @Value("${doghood.household.invite-url-base:http://localhost:3000/family}") String inviteUrlBase
    ) {
        if (inviteTtl == null || inviteTtl.isZero() || inviteTtl.isNegative()
                || inviteTtl.compareTo(Duration.ofDays(30)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.household.invite-ttl must be positive and at most 30 days");
        }
        String base = inviteUrlBase == null ? "" : inviteUrlBase.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.isEmpty() || !(base.startsWith("http://") || base.startsWith("https://"))) {
            throw new IllegalArgumentException(
                    "doghood.household.invite-url-base must be an http(s) URL");
        }
        this.members = members;
        this.invitations = invitations;
        this.users = users;
        this.emailOutbox = emailOutbox;
        this.tokens = tokens;
        this.rateLimits = rateLimits;
        this.inviteTtl = inviteTtl;
        this.inviteUrlBase = base;
    }

    @Transactional(readOnly = true)
    public HouseholdOverviewResponse overview(AuthenticatedUser caller) {
        Instant now = Instant.now();
        List<HouseholdMember> memberRows = members.findAllByOwnerIdOrderByCreatedAtAsc(caller.userId());
        Map<UUID, AppUser> memberUsers = usersById(memberRows.stream()
                .map(HouseholdMember::getMemberUserId)
                .toList());
        List<HouseholdMemberResponse> memberResponses = memberRows.stream()
                .map(member -> toMemberResponse(
                        member,
                        memberUsers.get(member.getMemberUserId())
                ))
                .toList();

        List<HouseholdInvitationResponse> invitationResponses =
                invitations.findAllByOwnerIdOrderByCreatedAtDesc(caller.userId()).stream()
                        .map(invitation -> toInvitationResponse(invitation, now))
                        .toList();

        List<HouseholdMember> sharedRows =
                members.findAllByMemberUserIdOrderByCreatedAtAsc(caller.userId());
        Map<UUID, AppUser> ownerUsers = usersById(sharedRows.stream()
                .map(HouseholdMember::getOwnerId)
                .toList());
        List<SharedHouseholdResponse> shared = new ArrayList<>();
        for (HouseholdMember sharedRow : sharedRows) {
            AppUser owner = ownerUsers.get(sharedRow.getOwnerId());
            if (owner != null && !owner.isDeleted()) {
                shared.add(new SharedHouseholdResponse(
                        sharedRow.getOwnerId(),
                        owner.getEmail(),
                        sharedRow.getRole(),
                        sharedRow.getCreatedAt()
                ));
            }
        }
        return new HouseholdOverviewResponse(memberResponses, invitationResponses, shared);
    }

    @Transactional
    public HouseholdInvitationResponse invite(
            AuthenticatedUser owner,
            HouseholdInvitationRequest request
    ) {
        rateLimits.enforce(
                RateLimitRule.HOUSEHOLD_INVITE_USER,
                "user",
                owner.userId().toString()
        );
        String email = normalizeEmail(request == null ? null : request.email());
        HouseholdRole role = request == null ? null : request.role();
        if (email == null || email.length() > MAX_EMAIL_LENGTH
                || !EMAIL_PATTERN.matcher(email).matches()
                || role == null || !role.isAssignable()) {
            throw new HouseholdValidationException();
        }
        if (email.equalsIgnoreCase(owner.email())) {
            throw new HouseholdConflictException();
        }

        Instant now = Instant.now();
        List<HouseholdInvitation> pending = new ArrayList<>(
                invitations.findAllByOwnerIdAndStatus(
                        owner.userId(), HouseholdInvitationStatus.PENDING));
        boolean expiredAny = false;
        for (HouseholdInvitation candidate : pending) {
            if (candidate.isPendingExpired(now)) {
                candidate.expire(now);
                expiredAny = true;
            }
        }
        if (expiredAny) {
            invitations.saveAllAndFlush(pending);
        }
        boolean duplicatePending = pending.stream()
                .anyMatch(candidate -> candidate.getStatus() == HouseholdInvitationStatus.PENDING
                        && candidate.getInviteeEmail().equals(email));
        long activePending = pending.stream()
                .filter(candidate -> candidate.getStatus() == HouseholdInvitationStatus.PENDING)
                .count();
        if (duplicatePending || activePending >= MAX_PENDING_INVITES) {
            throw new HouseholdConflictException();
        }
        if (members.countByOwnerId(owner.userId()) >= MAX_MEMBERS) {
            throw new HouseholdConflictException();
        }

        AppUser target = users.findByEmail(email).orElse(null);
        if (target != null && (target.getId().equals(owner.userId())
                || target.isDeleted()
                || members.existsByOwnerIdAndMemberUserId(owner.userId(), target.getId()))) {
            throw new HouseholdConflictException();
        }

        String rawToken = tokens.newToken();
        HouseholdInvitation invitation = new HouseholdInvitation(
                UUID.randomUUID(),
                owner.userId(),
                email,
                role,
                tokens.hash(rawToken),
                now,
                now.plus(inviteTtl)
        );
        try {
            invitations.saveAndFlush(invitation);
        } catch (DataIntegrityViolationException exception) {
            throw new HouseholdConflictException();
        }
        enqueueInvitationEmail(owner.email(), email, role, rawToken);
        return toInvitationResponse(invitation, now);
    }

    @Transactional(readOnly = true)
    public HouseholdInvitationPreviewResponse preview(
            AuthenticatedUser caller,
            String rawToken
    ) {
        HouseholdInvitation invitation = requireByToken(rawToken);
        assertInvitee(invitation, caller);
        Instant now = Instant.now();
        if (invitation.getStatus() != HouseholdInvitationStatus.PENDING) {
            throw new InvitationConflictException();
        }
        if (!invitation.getExpiresAt().isAfter(now)) {
            throw new InvitationExpiredException();
        }
        AppUser owner = users.findById(invitation.getOwnerId())
                .filter(user -> !user.isDeleted())
                .orElseThrow(InvitationNotFoundException::new);
        return new HouseholdInvitationPreviewResponse(
                owner.getEmail(),
                invitation.getRole(),
                invitation.getStatus(),
                invitation.getExpiresAt()
        );
    }

    @Transactional
    public SharedHouseholdResponse accept(AuthenticatedUser caller, String rawToken) {
        Instant now = Instant.now();
        HouseholdInvitation invitation = requireByTokenForUpdate(rawToken);
        assertInvitee(invitation, caller);
        if (invitation.getStatus() != HouseholdInvitationStatus.PENDING) {
            throw new InvitationConflictException();
        }
        if (!invitation.getExpiresAt().isAfter(now)) {
            throw new InvitationExpiredException();
        }
        AppUser owner = users.findById(invitation.getOwnerId())
                .filter(user -> !user.isDeleted() && user.isEnabled())
                .orElseThrow(InvitationNotFoundException::new);
        if (members.existsByOwnerIdAndMemberUserId(owner.getId(), caller.userId())) {
            throw new HouseholdConflictException();
        }
        HouseholdMember member = new HouseholdMember(
                UUID.randomUUID(),
                owner.getId(),
                caller.userId(),
                invitation.getRole(),
                now
        );
        try {
            members.saveAndFlush(member);
        } catch (DataIntegrityViolationException exception) {
            throw new HouseholdConflictException();
        }
        invitation.accept(now);
        invitations.saveAndFlush(invitation);
        return new SharedHouseholdResponse(
                owner.getId(),
                owner.getEmail(),
                member.getRole(),
                member.getCreatedAt()
        );
    }

    @Transactional
    public void decline(AuthenticatedUser caller, String rawToken) {
        Instant now = Instant.now();
        HouseholdInvitation invitation = requireByTokenForUpdate(rawToken);
        assertInvitee(invitation, caller);
        if (invitation.getStatus() != HouseholdInvitationStatus.PENDING) {
            throw new InvitationConflictException();
        }
        if (!invitation.getExpiresAt().isAfter(now)) {
            throw new InvitationExpiredException();
        }
        invitation.decline(now);
        invitations.saveAndFlush(invitation);
    }

    @Transactional
    public void revokeInvitation(AuthenticatedUser owner, UUID invitationId) {
        HouseholdInvitation invitation = invitations.findByIdForUpdate(invitationId)
                .filter(candidate -> candidate.getOwnerId().equals(owner.userId()))
                .orElseThrow(InvitationNotFoundException::new);
        Instant now = Instant.now();
        if (invitation.getStatus() != HouseholdInvitationStatus.PENDING) {
            throw new InvitationConflictException();
        }
        if (!invitation.getExpiresAt().isAfter(now)) {
            throw new InvitationExpiredException();
        }
        invitation.revoke(now);
        invitations.saveAndFlush(invitation);
    }

    @Transactional
    public HouseholdMemberResponse changeMemberRole(
            AuthenticatedUser owner,
            UUID memberUserId,
            HouseholdMemberRoleRequest request
    ) {
        HouseholdRole role = request == null ? null : request.role();
        if (role == null || !role.isAssignable()) {
            throw new HouseholdValidationException();
        }
        HouseholdMember member = members.findByOwnerIdAndMemberUserId(owner.userId(), memberUserId)
                .orElseThrow(HouseholdMemberNotFoundException::new);
        if (member.getRole() != role) {
            member.changeRole(role, Instant.now().truncatedTo(ChronoUnit.MICROS));
            members.saveAndFlush(member);
        }
        AppUser user = users.findById(memberUserId)
                .orElseThrow(HouseholdMemberNotFoundException::new);
        return toMemberResponse(member, user);
    }

    @Transactional
    public void removeMember(AuthenticatedUser owner, UUID memberUserId) {
        HouseholdMember member = members.findByOwnerIdAndMemberUserId(owner.userId(), memberUserId)
                .orElseThrow(HouseholdMemberNotFoundException::new);
        members.delete(member);
        members.flush();
    }

    private HouseholdInvitation requireByToken(String rawToken) {
        String token = validateRawToken(rawToken);
        return invitations.findByTokenHash(tokens.hash(token))
                .orElseThrow(InvitationNotFoundException::new);
    }

    private HouseholdInvitation requireByTokenForUpdate(String rawToken) {
        String token = validateRawToken(rawToken);
        return invitations.findByTokenHashForUpdate(tokens.hash(token))
                .orElseThrow(InvitationNotFoundException::new);
    }

    private String validateRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 512) {
            throw new InvitationNotFoundException();
        }
        return rawToken.trim();
    }

    private void assertInvitee(HouseholdInvitation invitation, AuthenticatedUser caller) {
        String callerEmail = normalizeEmail(caller.email());
        if (callerEmail == null || !callerEmail.equals(invitation.getInviteeEmail())) {
            throw new InvitationEmailMismatchException();
        }
    }

    private void enqueueInvitationEmail(
            String ownerEmail,
            String inviteeEmail,
            HouseholdRole role,
            String rawToken
    ) {
        String link = inviteUrlBase + "?invite=" + rawToken;
        long days = Math.max(1, inviteTtl.toDays());
        String body = "Здравствуйте!\n\n"
                + "Пользователь " + ownerEmail + " приглашает вас в семейный доступ Doghood "
                + "с ролью «" + roleLabel(role) + "».\n"
                + "Чтобы принять приглашение, войдите или зарегистрируйтесь с этим же email "
                + "и откройте ссылку:\n"
                + link + "\n\n"
                + "Ссылка действует " + days + " дн. "
                + "Если вы не ожидали приглашение, просто проигнорируйте это письмо.\n";
        emailOutbox.enqueue(inviteeEmail, "Приглашение в семейный доступ Doghood", body);
    }

    private Map<UUID, AppUser> usersById(List<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, AppUser> result = new HashMap<>();
        for (AppUser user : users.findAllById(ids.stream().distinct().toList())) {
            result.put(user.getId(), user);
        }
        return result;
    }

    private HouseholdMemberResponse toMemberResponse(HouseholdMember member, AppUser user) {
        return new HouseholdMemberResponse(
                member.getMemberUserId(),
                user == null ? "" : user.getEmail(),
                member.getRole(),
                member.getCreatedAt()
        );
    }

    private HouseholdInvitationResponse toInvitationResponse(
            HouseholdInvitation invitation,
            Instant now
    ) {
        HouseholdInvitationStatus status = invitation.getStatus();
        if (status == HouseholdInvitationStatus.PENDING && !invitation.getExpiresAt().isAfter(now)) {
            status = HouseholdInvitationStatus.EXPIRED;
        }
        return new HouseholdInvitationResponse(
                invitation.getId(),
                invitation.getInviteeEmail(),
                invitation.getRole(),
                status,
                invitation.getCreatedAt(),
                invitation.getExpiresAt(),
                invitation.getRespondedAt()
        );
    }

    private static String normalizeEmail(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    private static String roleLabel(HouseholdRole role) {
        return role == HouseholdRole.FAMILY_ADMIN ? "Семейный администратор" : "Участник";
    }
}
