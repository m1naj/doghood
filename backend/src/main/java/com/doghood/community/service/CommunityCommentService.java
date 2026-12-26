package com.doghood.community.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.dto.CommunityCommentPageResponse;
import com.doghood.community.api.dto.CommunityCommentRequest;
import com.doghood.community.api.dto.CommunityCommentResponse;
import com.doghood.community.api.exception.CommunityCommentConflictException;
import com.doghood.community.api.exception.CommunityCommentNotFoundException;
import com.doghood.community.api.exception.CommunityCommentValidationException;
import com.doghood.community.api.exception.CommunityPostContextException;
import com.doghood.community.api.exception.CommunityPostNotFoundException;
import com.doghood.community.api.exception.InvalidCommunityFilterException;
import com.doghood.community.domain.CommunityComment;
import com.doghood.community.domain.CommunityCommentStatus;
import com.doghood.community.domain.CommunityPost;
import com.doghood.community.domain.CommunityPostStatus;
import com.doghood.community.photo.api.dto.CommunityCommentPhotoResponse;
import com.doghood.community.photo.service.CommunityCommentPhotoService;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;
import com.doghood.community.reaction.service.CommunityReactionService;
import com.doghood.community.repo.CommunityCommentRepository;
import com.doghood.community.repo.CommunityPostRepository;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.owner.service.AuthorDirectoryService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class CommunityCommentService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final int POST_PREVIEW_LENGTH = 160;
    private static final List<UUID> NO_HIDDEN_AUTHORS =
            List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final CommunityCommentRepository comments;
    private final CommunityPostRepository posts;
    private final OwnerProfileRepository profiles;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final BlockVisibilityService blockVisibility;
    private final PublisherTrustService trust;
    private final CommunityReactionService reactions;
    private final AuthorDirectoryService authorDirectory;
    private final CommunityCommentPhotoService commentPhotos;
    private final ApplicationEventPublisher events;

    public CommunityCommentService(
            CommunityCommentRepository comments,
            CommunityPostRepository posts,
            OwnerProfileRepository profiles,
            RateLimitService rateLimits,
            NotificationService notifications,
            BlockVisibilityService blockVisibility,
            PublisherTrustService trust,
            CommunityReactionService reactions,
            AuthorDirectoryService authorDirectory,
            CommunityCommentPhotoService commentPhotos,
            ApplicationEventPublisher events
    ) {
        this.comments = comments;
        this.posts = posts;
        this.profiles = profiles;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.blockVisibility = blockVisibility;
        this.trust = trust;
        this.reactions = reactions;
        this.authorDirectory = authorDirectory;
        this.commentPhotos = commentPhotos;
        this.events = events;
    }

    @Transactional
    public CommunityCommentResponse create(
            AuthenticatedUser author,
            UUID postId,
            CommunityCommentRequest request
    ) {
        rateLimits.enforce(
                RateLimitRule.COMMUNITY_COMMENT_USER,
                "user",
                author.userId().toString()
        );
        requireOnboarded(author.userId());
        CommunityPost post = requirePublishedPost(postId);
        String body = normalizedBody(request == null ? null : request.body());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        CommunityComment comment = new CommunityComment(
                UUID.randomUUID(),
                post.getId(),
                author.userId(),
                body,
                now
        );
        boolean trusted = trust.isTrusted(author.userId());
        if (trusted) {
            comment.publishByTrusted(now);
        }
        comments.save(comment);
        if (trusted) {
            notifications.notifyCommunityCommentPublished(comment, post);
        }
        ReactionSummaryResponse summary = reactions
                .summariesForComments(author.userId(), List.of(comment.getId()))
                .get(comment.getId());
        AuthorSummaryResponse authorSummary = authorDirectory
                .summariesForAuthors(List.of(author.userId()))
                .get(author.userId());
        return toResponse(comment, List.of(), summary, authorSummary);
    }

    /**
     * Published comments of a published post, oldest first. Blocked authors are
     * hidden mutually for authenticated viewers (guests have no hidden authors).
     */
    @Transactional(readOnly = true)
    public CommunityCommentPageResponse list(
            AuthenticatedUser viewer,
            UUID postId,
            String limitRaw,
            String offsetRaw
    ) {
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);
        Set<UUID> hidden = viewer == null
                ? Set.of()
                : blockVisibility.hiddenAuthorIds(viewer.userId());
        CommunityPost post = requirePublishedPost(postId);
        if (hidden.contains(post.getAuthorId())) {
            throw new CommunityPostNotFoundException();
        }
        List<UUID> excludedAuthors = hidden.isEmpty() ? NO_HIDDEN_AUTHORS : new ArrayList<>(hidden);
        Pageable window = PageRequest.of(
                0,
                offset + limit,
                Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"))
        );
        List<CommunityComment> rows = comments.findVisiblePublished(
                post.getId(), CommunityCommentStatus.PUBLISHED, excludedAuthors, window);
        long total = comments.countVisiblePublished(
                post.getId(), CommunityCommentStatus.PUBLISHED, excludedAuthors);
        List<CommunityComment> page = rows.stream().skip(offset).limit(limit).toList();
        Map<UUID, ReactionSummaryResponse> summaries = reactions.summariesForComments(
                viewer == null ? null : viewer.userId(),
                page.stream().map(CommunityComment::getId).toList());
        Map<UUID, AuthorSummaryResponse> authors = authorDirectory.summariesForAuthors(
                page.stream().map(CommunityComment::getAuthorId).toList());
        Map<UUID, List<CommunityCommentPhotoResponse>> photos =
                commentPhotos.findPhotosForComments(page.stream().map(CommunityComment::getId).toList());
        return new CommunityCommentPageResponse(
                page.stream()
                        .map(comment -> toResponse(
                                comment,
                                photos.getOrDefault(comment.getId(), List.of()),
                                summaries.get(comment.getId()),
                                authors.get(comment.getAuthorId())))
                        .toList(),
                total,
                limit,
                offset
        );
    }

    @Transactional(readOnly = true)
    public List<CommunityCommentResponse> listMine(AuthenticatedUser author) {
        List<CommunityComment> mine = comments.findAllByAuthorIdOrderByCreatedAtDescIdDesc(author.userId());
        Map<UUID, ReactionSummaryResponse> summaries = reactions.summariesForComments(
                author.userId(),
                mine.stream().map(CommunityComment::getId).toList());
        Map<UUID, AuthorSummaryResponse> authors = authorDirectory.summariesForAuthors(
                mine.stream().map(CommunityComment::getAuthorId).toList());
        Map<UUID, List<CommunityCommentPhotoResponse>> photos =
                commentPhotos.findPhotosForComments(mine.stream().map(CommunityComment::getId).toList());
        return mine.stream()
                .map(comment -> toResponse(
                        comment,
                        photos.getOrDefault(comment.getId(), List.of()),
                        summaries.get(comment.getId()),
                        authors.get(comment.getAuthorId())))
                .toList();
    }

    /**
     * Deleting is author-only. A missing comment and someone else's comment are
     * indistinguishable (404 comment_not_found).
     */
    @Transactional
    public void delete(AuthenticatedUser author, UUID commentId) {
        CommunityComment comment = comments.findById(commentId)
                .filter(candidate -> candidate.getAuthorId().equals(author.userId()))
                .orElseThrow(CommunityCommentNotFoundException::new);
        events.publishEvent(new CommunityCommentDeletingEvent(commentId));
        reactions.deleteForComment(commentId);
        comments.delete(comment);
    }

    @Transactional(readOnly = true)
    public Map<UUID, CommunityCommentModerationItem> getModerationItems(Collection<UUID> commentIds) {
        if (commentIds.isEmpty()) {
            return Map.of();
        }
        List<CommunityComment> found = comments.findAllById(commentIds);
        if (found.isEmpty()) {
            return Map.of();
        }
        List<UUID> postIds = found.stream().map(CommunityComment::getPostId).distinct().toList();
        Map<UUID, String> postBodies = new HashMap<>();
        for (CommunityPost post : posts.findAllById(postIds)) {
            postBodies.put(post.getId(), post.getBody());
        }
        Map<UUID, List<CommunityCommentPhotoResponse>> photoDetails =
                commentPhotos.findPhotosForComments(found.stream().map(CommunityComment::getId).toList());
        Map<UUID, CommunityCommentModerationItem> result = new HashMap<>();
        for (CommunityComment comment : found) {
            String postBody = postBodies.get(comment.getPostId());
            result.put(comment.getId(), new CommunityCommentModerationItem(
                    comment.getId(),
                    comment.getPostId(),
                    excerpt(postBody, POST_PREVIEW_LENGTH),
                    comment.getBody(),
                    comment.getCreatedAt(),
                    photoDetails.getOrDefault(comment.getId(), List.of())
            ));
        }
        return result;
    }

    @Transactional
    public Instant publish(UUID commentId, UUID moderatorId) {
        CommunityComment comment = requirePendingForModeration(commentId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        comment.publish(moderatorId, at);
        notifications.notifyModerationApproved(
                comment.getAuthorId(),
                ModerationTargetType.COMMUNITY_COMMENT,
                comment.getId(),
                "/community"
        );
        posts.findById(comment.getPostId())
                .ifPresent(post -> notifications.notifyCommunityCommentPublished(comment, post));
        return at;
    }

    @Transactional
    public Instant reject(
            UUID commentId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String commentText
    ) {
        if (reason == null) {
            throw new CommunityCommentValidationException();
        }
        CommunityComment comment = requirePendingForModeration(commentId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        comment.reject(moderatorId, at, reason, commentText);
        notifications.notifyModerationRejected(
                comment.getAuthorId(),
                ModerationTargetType.COMMUNITY_COMMENT,
                comment.getId(),
                reason,
                commentText,
                "/community"
        );
        return at;
    }

    @Transactional
    public void overturnRejection(UUID commentId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        CommunityComment comment = comments.findForUpdate(commentId)
                .orElseThrow(CommunityCommentNotFoundException::new);
        if (comment.getStatus() != CommunityCommentStatus.REJECTED) {
            throw new CommunityCommentConflictException();
        }
        comment.publishOnAppeal(adminId, at);
        posts.findById(comment.getPostId())
                .ifPresent(post -> notifications.notifyCommunityCommentPublished(comment, post));
    }

    @Transactional(readOnly = true)
    public Optional<AppealTargetInfo> getAppealTarget(UUID commentId) {
        return comments.findById(commentId)
                .map(comment -> new AppealTargetInfo(
                        comment.getId(),
                        comment.getAuthorId(),
                        comment.getStatus() == CommunityCommentStatus.REJECTED,
                        comment.getModeratedAt()
                ));
    }

    @Transactional(readOnly = true)
    public Optional<ReportTargetInfo> getReportTarget(UUID commentId) {
        return comments.findById(commentId)
                .map(comment -> new ReportTargetInfo(
                        comment.getId(),
                        comment.getAuthorId(),
                        isPubliclyReadable(comment)
                ));
    }

    @Transactional(readOnly = true)
    public Optional<BlockTargetInfo> getBlockTarget(UUID commentId) {
        return comments.findById(commentId)
                .map(comment -> new BlockTargetInfo(
                        comment.getId(),
                        comment.getAuthorId(),
                        isPubliclyReadable(comment)
                ));
    }

    private boolean isPubliclyReadable(CommunityComment comment) {
        if (comment.getStatus() != CommunityCommentStatus.PUBLISHED) {
            return false;
        }
        return posts.findById(comment.getPostId())
                .filter(post -> post.getStatus() == CommunityPostStatus.PUBLISHED)
                .isPresent();
    }

    private CommunityComment requirePendingForModeration(UUID commentId) {
        CommunityComment comment = comments.findForUpdate(commentId)
                .orElseThrow(CommunityCommentNotFoundException::new);
        if (comment.getStatus() != CommunityCommentStatus.NEEDS_REVIEW) {
            throw new CommunityCommentConflictException();
        }
        return comment;
    }

    private CommunityPost requirePublishedPost(UUID postId) {
        return posts.findById(postId)
                .filter(post -> post.getStatus() == CommunityPostStatus.PUBLISHED)
                .orElseThrow(CommunityPostNotFoundException::new);
    }

    private void requireOnboarded(UUID userId) {
        boolean onboarded = profiles.findByUserId(userId)
                .filter(OwnerProfile::isOnboardingCompleted)
                .isPresent();
        if (!onboarded) {
            throw new CommunityPostContextException();
        }
    }

    private static CommunityCommentResponse toResponse(
            CommunityComment comment,
            List<CommunityCommentPhotoResponse> photos,
            ReactionSummaryResponse summary,
            AuthorSummaryResponse author
    ) {
        return new CommunityCommentResponse(
                comment.getId(),
                comment.getPostId(),
                comment.getBody(),
                photos,
                author,
                comment.getStatus(),
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                comment.getPublishedAt(),
                comment.getModeratedAt(),
                comment.getRejectionReason(),
                comment.getRejectionComment(),
                comment.isAutoPublished(),
                summary
        );
    }

    private static String normalizedBody(String raw) {
        String body = raw == null ? "" : raw.trim();
        if (body.isEmpty() || body.length() > 1000) {
            throw new CommunityCommentValidationException();
        }
        return body;
    }

    private static String excerpt(String raw, int maxLength) {
        if (raw == null) {
            return "";
        }
        String collapsed = raw.trim().replaceAll("\\s+", " ");
        if (collapsed.length() <= maxLength) {
            return collapsed;
        }
        int cut = Math.max(1, maxLength - 1);
        return collapsed.substring(0, cut).stripTrailing() + "…";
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
