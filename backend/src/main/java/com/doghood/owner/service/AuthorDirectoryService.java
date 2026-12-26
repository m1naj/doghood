package com.doghood.owner.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.identity.domain.AppUser;
import com.doghood.owner.api.dto.AuthorFollowResponse;
import com.doghood.owner.api.dto.AuthorListEntryResponse;
import com.doghood.owner.api.dto.AuthorListPageResponse;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.owner.api.dto.ProfileAvatarResponse;
import com.doghood.owner.api.dto.PublicAuthorProfileResponse;
import com.doghood.owner.api.exception.FollowSelfException;
import com.doghood.owner.api.exception.InvalidAuthorListFilterException;
import com.doghood.owner.api.exception.ProfileNotFoundException;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.AuthorFollowRepository;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Public author directory, follows and profile visibility rules. Blocking is
 * mutual: blocked/missing/deleted/disabled profiles all answer 404
 * profile_not_found. Follow rows are keyed by account ids while API paths use
 * the public lowercase username; account UUIDs/emails never leave this module.
 */
@Service
public class AuthorDirectoryService {

    public static final int LIST_DEFAULT_LIMIT = 20;
    public static final int LIST_MAX_LIMIT = 50;
    private static final int LIST_MAX_OFFSET = 10_000;

    private final OwnerProfileRepository profiles;
    private final AuthorFollowRepository follows;
    private final ProfileAvatarService avatars;
    private final BlockVisibilityService blockVisibility;
    private final RateLimitService rateLimits;

    public AuthorDirectoryService(
            OwnerProfileRepository profiles,
            AuthorFollowRepository follows,
            ProfileAvatarService avatars,
            BlockVisibilityService blockVisibility,
            RateLimitService rateLimits
    ) {
        this.profiles = profiles;
        this.follows = follows;
        this.avatars = avatars;
        this.blockVisibility = blockVisibility;
        this.rateLimits = rateLimits;
    }

    @Transactional(readOnly = true)
    public AuthorDirectoryEntry requireVisible(UUID viewerId, String rawUsername) {
        String username = rawUsername == null ? "" : rawUsername.trim().toLowerCase(java.util.Locale.ROOT);
        if (username.isEmpty() || username.length() > 30) {
            throw new ProfileNotFoundException();
        }
        OwnerProfile profile = profiles.findByUsernameWithUser(username)
                .filter(candidate -> isPublicAccount(candidate.getUser()))
                .orElseThrow(ProfileNotFoundException::new);
        UUID authorId = profile.getUser().getId();
        if (viewerId != null && !viewerId.equals(authorId)
                && blockVisibility.hiddenAuthorIds(viewerId).contains(authorId)) {
            throw new ProfileNotFoundException();
        }
        return new AuthorDirectoryEntry(
                authorId,
                profile.getUsername(),
                profile.getDisplayName(),
                profile.getBio(),
                profile.getUser().isTrustedPublisher()
        );
    }

    @Transactional(readOnly = true)
    public PublicAuthorProfileResponse getPublicProfile(UUID viewerId, String username) {
        return getPublicProfile(viewerId, username, 0);
    }

    @Transactional(readOnly = true)
    public PublicAuthorProfileResponse getPublicProfile(UUID viewerId, String username, long postsCount) {
        AuthorDirectoryEntry entry = requireVisible(viewerId, username);
        return new PublicAuthorProfileResponse(
                entry.username(),
                entry.displayName(),
                entry.bio(),
                entry.trustedPublisher(),
                avatars.findForUser(entry.userId()),
                postsCount,
                follows.countByFolloweeId(entry.userId()),
                follows.countByFollowerId(entry.userId()),
                viewerId != null && follows.existsByFollowerIdAndFolloweeId(viewerId, entry.userId()),
                viewerId != null && viewerId.equals(entry.userId())
        );
    }

    @Transactional(readOnly = true)
    public List<UUID> followingIds(UUID viewerId) {
        if (viewerId == null) {
            return List.of();
        }
        return follows.findFolloweeIdsByFollowerId(viewerId);
    }

    /**
     * Public followers list newest-follow first. Deleted/disabled profiles and
     * accounts hidden by a mutual block are omitted before total/paging; guests
     * see all public accounts. Hidden/missing target profile stays 404.
     */
    @Transactional(readOnly = true)
    public AuthorListPageResponse listFollowers(
            UUID viewerId,
            String rawUsername,
            String limitRaw,
            String offsetRaw
    ) {
        AuthorDirectoryEntry target = requireVisible(viewerId, rawUsername);
        return listEntries(
                viewerId,
                follows.findFollowerIdsByFolloweeId(target.userId()),
                limitRaw,
                offsetRaw
        );
    }

    /** Public following list newest-follow first with the same visibility rules. */
    @Transactional(readOnly = true)
    public AuthorListPageResponse listFollowing(
            UUID viewerId,
            String rawUsername,
            String limitRaw,
            String offsetRaw
    ) {
        AuthorDirectoryEntry target = requireVisible(viewerId, rawUsername);
        return listEntries(
                viewerId,
                follows.findOrderedFolloweeIdsByFollowerId(target.userId()),
                limitRaw,
                offsetRaw
        );
    }

    @Transactional
    public AuthorFollowResponse follow(UUID followerId, String username) {
        rateLimits.enforce(RateLimitRule.FOLLOW_USER, "user", followerId.toString());
        AuthorDirectoryEntry target = requireVisible(followerId, username);
        if (target.userId().equals(followerId)) {
            throw new FollowSelfException();
        }
        if (!follows.existsByFollowerIdAndFolloweeId(followerId, target.userId())) {
            follows.insertIfAbsent(
                    UUID.randomUUID(),
                    followerId,
                    target.userId(),
                    java.sql.Timestamp.from(Instant.now().truncatedTo(ChronoUnit.MICROS))
            );
        }
        return followState(followerId, target.userId());
    }

    @Transactional
    public AuthorFollowResponse unfollow(UUID followerId, String username) {
        rateLimits.enforce(RateLimitRule.FOLLOW_USER, "user", followerId.toString());
        AuthorDirectoryEntry target = requireVisible(followerId, username);
        if (target.userId().equals(followerId)) {
            throw new FollowSelfException();
        }
        follows.deletePair(followerId, target.userId());
        return followState(followerId, target.userId());
    }

    @Transactional(readOnly = true)
    public Map<UUID, AuthorSummaryResponse> summariesForAuthors(Collection<UUID> authorIds) {
        if (authorIds == null || authorIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> distinct = authorIds.stream().distinct().toList();
        Map<UUID, OwnerProfile> byUserId = new HashMap<>();
        for (OwnerProfile profile : profiles.findAllByUserIdInWithUser(distinct)) {
            if (isPublicAccount(profile.getUser())) {
                byUserId.put(profile.getUser().getId(), profile);
            }
        }
        Map<UUID, ProfileAvatarResponse> avatarByUser = avatars.findForUsers(byUserId.keySet());
        Map<UUID, AuthorSummaryResponse> result = new HashMap<>();
        for (Map.Entry<UUID, OwnerProfile> item : byUserId.entrySet()) {
            OwnerProfile profile = item.getValue();
            ProfileAvatarResponse avatar = avatarByUser.get(item.getKey());
            result.put(item.getKey(), new AuthorSummaryResponse(
                    profile.getUsername(),
                    profile.getDisplayName(),
                    avatar == null ? null : avatar.downloadUrl(),
                    avatar == null ? null : avatar.downloadUrlExpiresAt(),
                    profile.getUser().isTrustedPublisher()
            ));
        }
        return result;
    }

    /** Removes follows in both directions when an account blocks another author. */
    @org.springframework.context.event.EventListener
    public void onUserBlocked(com.doghood.blocks.service.UserBlockedEvent event) {
        follows.deleteBothDirections(event.blockerId(), event.blockedId());
    }

    private AuthorFollowResponse followState(UUID followerId, UUID targetId) {
        return new AuthorFollowResponse(
                follows.existsByFollowerIdAndFolloweeId(followerId, targetId),
                follows.countByFolloweeId(targetId),
                follows.countByFollowerId(targetId)
        );
    }

    private AuthorListPageResponse listEntries(
            UUID viewerId,
            List<UUID> orderedIds,
            String limitRaw,
            String offsetRaw
    ) {
        int limit = parseListLimit(limitRaw);
        int offset = parseListOffset(offsetRaw);
        Set<UUID> hidden = viewerId == null ? Set.of() : blockVisibility.hiddenAuthorIds(viewerId);
        List<UUID> candidates = orderedIds.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .filter(id -> !hidden.contains(id))
                .toList();
        Map<UUID, AuthorSummaryResponse> summaries = summariesForAuthors(candidates);
        List<UUID> visible = candidates.stream().filter(summaries::containsKey).toList();
        long total = visible.size();
        List<UUID> page = visible.stream().skip(offset).limit(limit).toList();
        Set<UUID> viewerFollowing = viewerId == null
                ? Set.of()
                : new HashSet<>(follows.findFolloweeIdsByFollowerId(viewerId));
        List<AuthorListEntryResponse> items = page.stream()
                .map(id -> new AuthorListEntryResponse(
                        summaries.get(id),
                        viewerFollowing.contains(id),
                        viewerId != null && viewerId.equals(id)
                ))
                .toList();
        return new AuthorListPageResponse(items, total, limit, offset);
    }

    private static int parseListLimit(String raw) {
        if (raw == null) {
            return LIST_DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > LIST_MAX_LIMIT) {
                throw new InvalidAuthorListFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidAuthorListFilterException();
        }
    }

    private static int parseListOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > LIST_MAX_OFFSET) {
                throw new InvalidAuthorListFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidAuthorListFilterException();
        }
    }

    private static boolean isPublicAccount(AppUser user) {
        return user != null && !user.isDeleted() && user.isEnabled();
    }

    public record AuthorDirectoryEntry(
            UUID userId,
            String username,
            String displayName,
            String bio,
            boolean trustedPublisher
    ) {
    }
}
