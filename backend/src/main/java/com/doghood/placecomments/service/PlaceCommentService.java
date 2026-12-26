package com.doghood.placecomments.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.owner.service.AuthorDirectoryService;
import com.doghood.placecomments.api.dto.PlaceCommentPageResponse;
import com.doghood.placecomments.api.dto.PlaceCommentRequest;
import com.doghood.placecomments.api.dto.PlaceCommentResponse;
import com.doghood.placecomments.api.exception.InvalidPlaceCommentFilterException;
import com.doghood.placecomments.api.exception.PlaceCommentConflictException;
import com.doghood.placecomments.api.exception.PlaceCommentNotAllowedException;
import com.doghood.placecomments.api.exception.PlaceCommentNotFoundException;
import com.doghood.placecomments.api.exception.PlaceCommentValidationException;
import com.doghood.placecomments.domain.PlaceComment;
import com.doghood.placecomments.domain.PlaceCommentStatus;
import com.doghood.placecomments.repo.PlaceCommentRepository;
import com.doghood.places.api.exception.PlaceNotFoundException;
import com.doghood.places.service.PlaceReviewTarget;
import com.doghood.places.service.PlaceService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.data.domain.PageRequest;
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
public class PlaceCommentService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final List<UUID> NO_HIDDEN_AUTHORS =
            List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final PlaceCommentRepository comments;
    private final PlaceService places;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final BlockVisibilityService blockVisibility;
    private final PublisherTrustService trust;
    private final AuthorDirectoryService authors;

    public PlaceCommentService(
            PlaceCommentRepository comments,
            PlaceService places,
            RateLimitService rateLimits,
            NotificationService notifications,
            BlockVisibilityService blockVisibility,
            PublisherTrustService trust,
            AuthorDirectoryService authors
    ) {
        this.comments = comments;
        this.places = places;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.blockVisibility = blockVisibility;
        this.trust = trust;
        this.authors = authors;
    }

    @Transactional
    public PlaceCommentResponse create(UUID userId, UUID placeId, PlaceCommentRequest request) {
        rateLimits.enforce(RateLimitRule.PLACE_COMMENT_USER, "user", userId.toString());
        PlaceReviewTarget target = places.getReviewTarget(placeId);
        if (target.demo()) {
            throw new PlaceCommentNotAllowedException();
        }
        String body = normalizedBody(request == null ? null : request.body());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        PlaceComment comment = new PlaceComment(
                UUID.randomUUID(),
                placeId,
                userId,
                body,
                now
        );
        if (trust.isTrusted(userId)) {
            comment.publishByTrusted(now);
        }
        comments.save(comment);
        return PlaceCommentResponse.from(comment, authorFor(userId));
    }

    /**
     * Published comments of a publicly visible place, newest first. Authors
     * hidden from the authenticated viewer by mutual blocks are excluded before
     * total/paging are computed.
     */
    @Transactional(readOnly = true)
    public PlaceCommentPageResponse listPublished(
            UUID viewerId,
            UUID placeId,
            String limitRaw,
            String offsetRaw
    ) {
        places.getReviewTarget(placeId);
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);
        Set<UUID> hidden = blockVisibility.hiddenAuthorIds(viewerId);
        List<UUID> excludedAuthors = hidden.isEmpty() ? NO_HIDDEN_AUTHORS : new ArrayList<>(hidden);

        long total = comments.countVisiblePublished(
                placeId, PlaceCommentStatus.PUBLISHED, excludedAuthors);
        if (total == 0) {
            return new PlaceCommentPageResponse(List.of(), 0, limit, offset);
        }
        int fetchSize = offset + limit;
        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        List<PlaceComment> window = comments.findVisiblePublished(
                placeId,
                PlaceCommentStatus.PUBLISHED,
                excludedAuthors,
                PageRequest.of(0, fetchSize, newestFirst)
        );
        List<PlaceComment> page = window.stream().skip(offset).limit(limit).toList();
        Map<UUID, AuthorSummaryResponse> authorSummaries = authors.summariesForAuthors(
                page.stream().map(PlaceComment::getAuthorId).toList());
        List<PlaceCommentResponse> items = page.stream()
                .map(comment -> PlaceCommentResponse.from(
                        comment, authorSummaries.get(comment.getAuthorId())))
                .toList();
        return new PlaceCommentPageResponse(items, total, limit, offset);
    }

    @Transactional(readOnly = true)
    public List<PlaceCommentResponse> listMine(UUID userId, UUID placeId) {
        places.getReviewTarget(placeId);
        List<PlaceComment> mine =
                comments.findAllByPlaceIdAndAuthorIdOrderByCreatedAtDescIdDesc(placeId, userId);
        AuthorSummaryResponse author = authorFor(userId);
        return mine.stream()
                .map(comment -> PlaceCommentResponse.from(comment, author))
                .toList();
    }

    private AuthorSummaryResponse authorFor(UUID userId) {
        return authors.summariesForAuthors(List.of(userId)).get(userId);
    }

    /**
     * Deleting is author-only. Missing and foreign comments are indistinguishable
     * (404 comment_not_found).
     */
    @Transactional
    public void delete(UUID userId, UUID commentId) {
        PlaceComment comment = comments.findById(commentId)
                .filter(candidate -> candidate.getAuthorId().equals(userId))
                .orElseThrow(PlaceCommentNotFoundException::new);
        comments.delete(comment);
    }

    @Transactional(readOnly = true)
    public Map<UUID, PlaceCommentModerationItem> getModerationItems(Collection<UUID> commentIds) {
        if (commentIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, PlaceCommentModerationItem> result = new HashMap<>();
        for (PlaceComment comment : comments.findAllById(commentIds)) {
            result.put(comment.getId(), new PlaceCommentModerationItem(
                    comment.getId(),
                    comment.getPlaceId(),
                    comment.getBody(),
                    comment.getCreatedAt()
            ));
        }
        return result;
    }

    @Transactional
    public Instant publish(UUID commentId, UUID moderatorId) {
        PlaceComment comment = requirePendingForModeration(commentId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        comment.publish(moderatorId, at);
        notifications.notifyModerationApproved(
                comment.getAuthorId(),
                ModerationTargetType.PLACE_COMMENT,
                comment.getId(),
                "/places/" + comment.getPlaceId()
        );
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
            throw new PlaceCommentValidationException();
        }
        PlaceComment comment = requirePendingForModeration(commentId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        comment.reject(moderatorId, at, reason, commentText);
        notifications.notifyModerationRejected(
                comment.getAuthorId(),
                ModerationTargetType.PLACE_COMMENT,
                comment.getId(),
                reason,
                commentText,
                "/places/" + comment.getPlaceId()
        );
        return at;
    }

    @Transactional
    public void overturnRejection(UUID commentId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        PlaceComment comment = comments.findForUpdate(commentId)
                .orElseThrow(PlaceCommentNotFoundException::new);
        if (comment.getModerationStatus() != PlaceCommentStatus.REJECTED) {
            throw new PlaceCommentConflictException();
        }
        comment.publishOnAppeal(adminId, at);
    }

    @Transactional(readOnly = true)
    public Optional<AppealTargetInfo> getAppealTarget(UUID commentId) {
        return comments.findById(commentId)
                .map(comment -> new AppealTargetInfo(
                        comment.getId(),
                        comment.getAuthorId(),
                        comment.getModerationStatus() == PlaceCommentStatus.REJECTED,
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

    @Transactional(readOnly = true)
    public Optional<UUID> findPlaceId(UUID commentId) {
        return comments.findById(commentId).map(PlaceComment::getPlaceId);
    }

    private boolean isPubliclyReadable(PlaceComment comment) {
        if (comment.getModerationStatus() != PlaceCommentStatus.PUBLISHED) {
            return false;
        }
        try {
            places.getReviewTarget(comment.getPlaceId());
            return true;
        } catch (PlaceNotFoundException exception) {
            return false;
        }
    }

    private PlaceComment requirePendingForModeration(UUID commentId) {
        PlaceComment comment = comments.findForUpdate(commentId)
                .orElseThrow(PlaceCommentNotFoundException::new);
        if (comment.getModerationStatus() != PlaceCommentStatus.NEEDS_REVIEW) {
            throw new PlaceCommentConflictException();
        }
        return comment;
    }

    private static String normalizedBody(String raw) {
        String body = raw == null ? "" : raw.trim();
        if (body.isEmpty() || body.length() > 1000) {
            throw new PlaceCommentValidationException();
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
                throw new InvalidPlaceCommentFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidPlaceCommentFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidPlaceCommentFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidPlaceCommentFilterException();
        }
    }
}
