package com.doghood.admin.service;

import com.doghood.admin.api.dto.AdminUserItem;
import com.doghood.admin.api.exception.AdminConflictException;
import com.doghood.admin.api.exception.AdminUserNotFoundException;
import com.doghood.admin.api.exception.AdminValidationException;
import com.doghood.common.security.UserRole;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.identity.repo.AuthSessionRepository;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.service.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Operational account management for the admin panel. ADMIN role itself is
 * never grantable or removable through the API, and admins cannot block or
 * demote themselves.
 */
@Service
public class AdminUserService {

    private final AppUserRepository users;
    private final AuthSessionRepository sessions;
    private final AuditLogService audit;

    public AdminUserService(
            AppUserRepository users,
            AuthSessionRepository sessions,
            AuditLogService audit
    ) {
        this.users = users;
        this.sessions = sessions;
        this.audit = audit;
    }

    @Transactional
    public AdminUserItem changeRole(UUID adminId, UUID targetId, UserRole nextRole) {
        if (nextRole != UserRole.USER && nextRole != UserRole.MODERATOR) {
            // Granting/removing ADMIN stays operational (SQL) only.
            throw new AdminValidationException();
        }
        AppUser target = requireEditableUser(adminId, targetId);
        if (target.getRole() == nextRole) {
            throw new AdminConflictException();
        }
        UserRole previous = target.getRole();
        target.changeRole(nextRole);
        users.save(target);
        audit.record(
                adminId,
                ModerationActionType.USER_ROLE_CHANGED,
                ModerationTargetType.USER,
                target.getId(),
                previous.name() + "->" + nextRole.name(),
                Instant.now().truncatedTo(ChronoUnit.MICROS)
        );
        return toItem(target);
    }

    @Transactional
    public AdminUserItem changeTrust(UUID adminId, UUID targetId, boolean trusted) {
        if (targetId == null) {
            throw new AdminUserNotFoundException();
        }
        AppUser target = requireEditableUser(adminId, targetId);
        // MODERATOR/ADMIN roles carry the trusted flag automatically; manual
        // grant/revoke applies only to regular USER accounts.
        if (target.getRole().canModerate()) {
            throw new AdminConflictException();
        }
        if (target.hasExplicitTrust() == trusted) {
            throw new AdminConflictException();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (trusted) {
            target.grantTrustManually(adminId, now);
            users.save(target);
            audit.record(
                    adminId,
                    ModerationActionType.USER_TRUST_GRANTED,
                    ModerationTargetType.USER,
                    target.getId(),
                    "source=MANUAL",
                    now
            );
        } else {
            String previous = target.getTrustedSource() == null
                    ? "UNKNOWN"
                    : target.getTrustedSource().name();
            target.revokeTrust();
            users.save(target);
            audit.record(
                    adminId,
                    ModerationActionType.USER_TRUST_REVOKED,
                    ModerationTargetType.USER,
                    target.getId(),
                    "previous=" + previous,
                    now
            );
        }
        return toItem(target);
    }

    @Transactional
    public AdminUserItem block(UUID adminId, UUID targetId, String rawReason) {
        String reason = normalizeReason(rawReason);
        AppUser target = requireEditableUser(adminId, targetId);
        if (target.isBlocked()) {
            throw new AdminConflictException();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        target.block(adminId, reason, now);
        users.save(target);
        sessions.revokeAllForUser(target.getId(), now);
        audit.record(
                adminId,
                ModerationActionType.USER_BLOCKED,
                ModerationTargetType.USER,
                target.getId(),
                null,
                now
        );
        return toItem(target);
    }

    @Transactional
    public AdminUserItem unblock(UUID adminId, UUID targetId) {
        AppUser target = requireEditableUser(adminId, targetId);
        if (!target.isBlocked()) {
            throw new AdminConflictException();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        target.unblock();
        users.save(target);
        audit.record(
                adminId,
                ModerationActionType.USER_UNBLOCKED,
                ModerationTargetType.USER,
                target.getId(),
                null,
                now
        );
        return toItem(target);
    }

    private AppUser requireEditableUser(UUID adminId, UUID targetId) {
        AppUser target = users.findById(targetId).orElseThrow(AdminUserNotFoundException::new);
        if (target.getId().equals(adminId)) {
            throw new AdminConflictException();
        }
        if (target.getRole() == UserRole.ADMIN || target.isDeleted()) {
            throw new AdminConflictException();
        }
        return target;
    }

    private AdminUserItem toItem(AppUser user) {
        String blockedByEmail = null;
        if (user.getBlockedBy() != null) {
            blockedByEmail = users.findById(user.getBlockedBy())
                    .filter(blocker -> !blocker.isDeleted())
                    .map(AppUser::getEmail)
                    .orElse(null);
        }
        return new AdminUserItem(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.isEmailVerified(),
                user.getCreatedAt(),
                user.getBlockedAt(),
                blockedByEmail,
                user.getBlockReason(),
                user.isPhoneVerified(),
                user.isTrustedPublisher(),
                user.getTrustedSource(),
                user.getTrustedAt()
        );
    }

    private static String normalizeReason(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() < 3 || trimmed.length() > 500) {
            throw new AdminValidationException();
        }
        return trimmed;
    }
}
