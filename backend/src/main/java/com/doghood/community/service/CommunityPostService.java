package com.doghood.community.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.api.CityRequiredException;
import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.community.api.dto.CommunityPostPageResponse;
import com.doghood.community.api.dto.CommunityPostRequest;
import com.doghood.community.api.dto.CommunityPostResponse;
import com.doghood.community.api.exception.CommunityPostConflictException;
import com.doghood.community.api.exception.CommunityPostContextException;
import com.doghood.community.api.exception.CommunityPostNotFoundException;
import com.doghood.community.api.exception.CommunityPostValidationException;
import com.doghood.community.api.exception.InvalidCommunityFilterException;
import com.doghood.community.domain.CommunityPost;
import com.doghood.community.domain.CommunityPostStatus;
import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;
import com.doghood.community.photo.service.CommunityPostPhotoService;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;
import com.doghood.community.reaction.service.CommunityReactionService;
import com.doghood.community.repo.CommunityPostRepository;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CommunityPostService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final List<UUID> NO_HIDDEN_AUTHORS =
            List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final CommunityPostRepository posts;
    private final OwnerProfileRepository profiles;
    private final CityRepository cities;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final BlockVisibilityService blockVisibility;
    private final PublisherTrustService trust;
    private final CommunityReactionService reactions;
    private final CommunityPostPhotoService postPhotos;
    private final ApplicationEventPublisher events;

    public CommunityPostService(
            CommunityPostRepository posts,
            OwnerProfileRepository profiles,
            CityRepository cities,
            RateLimitService rateLimits,
            NotificationService notifications,
            BlockVisibilityService blockVisibility,
            PublisherTrustService trust,
            CommunityReactionService reactions,
            CommunityPostPhotoService postPhotos,
            ApplicationEventPublisher events
    ) {
        this.posts = posts;
        this.profiles = profiles;
        this.cities = cities;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.blockVisibility = blockVisibility;
        this.trust = trust;
        this.reactions = reactions;
        this.postPhotos = postPhotos;
        this.events = events;
    }

    @Transactional
    public CommunityPostResponse create(AuthenticatedUser author, CommunityPostRequest request) {
        rateLimits.enforce(
                RateLimitRule.COMMUNITY_POST_USER,
                "user",
                author.userId().toString()
        );
        City city = requireCity(author.userId());
        String body = normalizedBody(request.body());
        Instant now = Instant.now();
        CommunityPost post = new CommunityPost(
                UUID.randomUUID(),
                author.userId(),
                city.getId(),
                body,
                now
        );
        boolean trusted = trust.isTrusted(author.userId());
        if (trusted) {
            post.publishByTrusted(now);
        }
        posts.save(post);
        if (trusted) {
            notifications.notifyCommunityPostPublished(post);
        }
        return toResponses(author.userId(), List.of(post), Map.of(city.getId(), city.getName())).get(0);
    }

    /**
     * Published posts of the requested city, or the viewer's profile city when
     * no cityId is given. Anonymous viewers must pass a public cityId.
     */
    @Transactional(readOnly = true)
    public CommunityPostPageResponse feed(
            AuthenticatedUser viewer,
            String cityIdRaw,
            String limitRaw,
            String offsetRaw
    ) {
        City city = resolveFeedCity(viewer, cityIdRaw);
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);

        Pageable window = PageRequest.of(
                0,
                offset + limit,
                Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"))
        );
        Set<UUID> hidden = viewer == null
                ? Set.of()
                : blockVisibility.hiddenAuthorIds(viewer.userId());
        List<UUID> excludedAuthors = hidden.isEmpty() ? NO_HIDDEN_AUTHORS : new ArrayList<>(hidden);
        List<CommunityPost> rows = posts.findVisibleFeed(
                city.getId(), CommunityPostStatus.PUBLISHED, excludedAuthors, window);
        long total = posts.countVisibleFeed(
                city.getId(), CommunityPostStatus.PUBLISHED, excludedAuthors);
        List<CommunityPost> page = rows.stream().skip(offset).limit(limit).toList();
        return new CommunityPostPageResponse(
                toResponses(viewer == null ? null : viewer.userId(), page, Map.of(city.getId(), city.getName())),
                total,
                limit,
                offset
        );
    }

    @Transactional(readOnly = true)
    public List<CommunityPostResponse> listMine(AuthenticatedUser author) {
        List<CommunityPost> mine = posts.findAllByAuthorIdOrderByCreatedAtDescIdDesc(author.userId());
        if (mine.isEmpty()) {
            return List.of();
        }
        List<UUID> cityIds = mine.stream().map(CommunityPost::getCityId).distinct().toList();
        Map<UUID, String> cityNames = new HashMap<>();
        for (City city : cities.findAllById(cityIds)) {
            cityNames.put(city.getId(), city.getName());
        }
        return toResponses(author.userId(), mine, cityNames);
    }

    /**
     * Deleting is author-only. A missing post and someone else's post are
     * indistinguishable (404).
     */
    @Transactional
    public void delete(AuthenticatedUser author, UUID postId) {
        CommunityPost post = posts.findById(postId)
                .filter(candidate -> candidate.getAuthorId().equals(author.userId()))
                .orElseThrow(CommunityPostNotFoundException::new);
        events.publishEvent(new CommunityPostDeletingEvent(postId));
        reactions.deleteForPost(postId);
        posts.delete(post);
    }

    @Transactional(readOnly = true)
    public Map<UUID, CommunityPostModerationItem> getModerationItems(Collection<UUID> postIds) {
        if (postIds.isEmpty()) {
            return Map.of();
        }
        List<CommunityPost> found = posts.findAllById(postIds);
        if (found.isEmpty()) {
            return Map.of();
        }
        List<UUID> cityIds = found.stream().map(CommunityPost::getCityId).distinct().toList();
        Map<UUID, String> cityNames = new HashMap<>();
        for (City city : cities.findAllById(cityIds)) {
            cityNames.put(city.getId(), city.getName());
        }
        Map<UUID, List<CommunityPostPhotoResponse>> photoDetails =
                postPhotos.findPhotosForPosts(
                        found.stream().map(CommunityPost::getId).toList());
        Map<UUID, CommunityPostModerationItem> result = new HashMap<>();
        for (CommunityPost post : found) {
            result.put(post.getId(), new CommunityPostModerationItem(
                    post.getId(),
                    post.getBody(),
                    cityNames.getOrDefault(post.getCityId(), "Город не указан"),
                    post.getCreatedAt(),
                    photoDetails.getOrDefault(post.getId(), List.of())
            ));
        }
        return result;
    }

    @Transactional
    public Instant publish(UUID postId, UUID moderatorId) {
        CommunityPost post = requirePendingForModeration(postId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        post.publish(moderatorId, at);
        notifications.notifyModerationApproved(
                post.getAuthorId(),
                ModerationTargetType.COMMUNITY_POST,
                post.getId(),
                "/community"
        );
        notifications.notifyCommunityPostPublished(post);
        return at;
    }

    @Transactional
    public Instant reject(
            UUID postId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (reason == null) {
            throw new CommunityPostValidationException();
        }
        CommunityPost post = requirePendingForModeration(postId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        post.reject(moderatorId, at, reason, comment);
        notifications.notifyModerationRejected(
                post.getAuthorId(),
                ModerationTargetType.COMMUNITY_POST,
                post.getId(),
                reason,
                comment,
                "/community"
        );
        return at;
    }

    @Transactional
    public void overturnRejection(UUID postId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        CommunityPost post = posts.findForUpdate(postId)
                .orElseThrow(CommunityPostNotFoundException::new);
        if (post.getStatus() != CommunityPostStatus.REJECTED) {
            throw new CommunityPostConflictException();
        }
        post.publishOnAppeal(adminId, at);
        notifications.notifyCommunityPostPublished(post);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<AppealTargetInfo> getAppealTarget(UUID postId) {
        return posts.findById(postId)
                .map(post -> new AppealTargetInfo(
                        post.getId(),
                        post.getAuthorId(),
                        post.getStatus() == CommunityPostStatus.REJECTED,
                        post.getModeratedAt()
                ));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<ReportTargetInfo> getReportTarget(UUID postId) {
        return posts.findById(postId)
                .map(post -> new ReportTargetInfo(
                        post.getId(),
                        post.getAuthorId(),
                        post.getStatus() == CommunityPostStatus.PUBLISHED
                ));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<BlockTargetInfo> getBlockTarget(UUID postId) {
        return posts.findById(postId)
                .map(post -> new BlockTargetInfo(
                        post.getId(),
                        post.getAuthorId(),
                        post.getStatus() == CommunityPostStatus.PUBLISHED
                ));
    }

    private CommunityPost requirePendingForModeration(UUID postId) {
        CommunityPost post = posts.findForUpdate(postId)
                .orElseThrow(CommunityPostNotFoundException::new);
        if (post.getStatus() != CommunityPostStatus.NEEDS_REVIEW) {
            throw new CommunityPostConflictException();
        }
        return post;
    }

    private City requireCity(UUID userId) {
        return profiles.findByUserId(userId)
                .filter(OwnerProfile::isOnboardingCompleted)
                .map(OwnerProfile::getCity)
                .orElseThrow(CommunityPostContextException::new);
    }

    private City resolveFeedCity(AuthenticatedUser viewer, String cityIdRaw) {
        if (cityIdRaw != null && !cityIdRaw.isBlank()) {
            UUID cityId;
            try {
                cityId = UUID.fromString(cityIdRaw.trim());
            } catch (IllegalArgumentException exception) {
                throw new InvalidCommunityFilterException();
            }
            return cities.findById(cityId)
                    .orElseThrow(InvalidCommunityFilterException::new);
        }
        if (viewer == null) {
            throw new CityRequiredException();
        }
        return requireCity(viewer.userId());
    }

    private List<CommunityPostResponse> toResponses(
            UUID viewerId,
            List<CommunityPost> rows,
            Map<UUID, String> cityNames
    ) {
        List<UUID> ids = rows.stream().map(CommunityPost::getId).toList();
        Map<UUID, ReactionSummaryResponse> summaries = reactions.summariesForPosts(viewerId, ids);
        Map<UUID, List<CommunityPostPhotoResponse>> photos =
                postPhotos.findPhotosForPosts(ids);
        List<CommunityPostResponse> result = new ArrayList<>(rows.size());
        for (CommunityPost post : rows) {
            result.add(new CommunityPostResponse(
                    post.getId(),
                    post.getBody(),
                    photos.getOrDefault(post.getId(), List.of()),
                    post.getCityId(),
                    cityNames.getOrDefault(post.getCityId(), "Город не указан"),
                    post.getStatus(),
                    post.getCreatedAt(),
                    post.getUpdatedAt(),
                    post.getPublishedAt(),
                    post.getModeratedAt(),
                    post.getRejectionReason(),
                    post.getRejectionComment(),
                    summaries.get(post.getId())
            ));
        }
        return result;
    }

    private static String normalizedBody(String raw) {
        String body = raw == null ? "" : raw.trim();
        if (body.length() < 10 || body.length() > 2000) {
            throw new CommunityPostValidationException();
        }
        return body;
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidCommunityFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidCommunityFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidCommunityFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidCommunityFilterException();
        }
    }
}
