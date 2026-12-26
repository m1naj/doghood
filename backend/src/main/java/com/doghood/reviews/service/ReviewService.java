package com.doghood.reviews.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.places.service.PlaceReviewTarget;
import com.doghood.places.service.PlaceService;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.reviews.api.dto.PlaceReviewPageResponse;
import com.doghood.reviews.api.dto.PlaceReviewRequest;
import com.doghood.reviews.api.dto.PlaceReviewResponse;
import com.doghood.owner.service.AuthorDirectoryService;
import com.doghood.reviews.api.exception.InvalidReviewFilterException;
import com.doghood.reviews.api.exception.ReviewAlreadyExistsException;
import com.doghood.reviews.api.exception.ReviewConflictException;
import com.doghood.reviews.api.exception.ReviewNotAllowedException;
import com.doghood.reviews.api.exception.ReviewNotFoundException;
import com.doghood.reviews.api.exception.ReviewValidationException;
import com.doghood.reviews.domain.PlaceReview;
import com.doghood.reviews.domain.ReviewModerationStatus;
import com.doghood.reviews.repo.PlaceReviewRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
public class ReviewService {

    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final List<UUID> NO_HIDDEN_AUTHORS =
            List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final PlaceReviewRepository reviews;
    private final PlaceService places;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final BlockVisibilityService blockVisibility;
    private final PublisherTrustService trust;
    private final AuthorDirectoryService authors;

    public ReviewService(
            PlaceReviewRepository reviews,
            PlaceService places,
            RateLimitService rateLimits,
            NotificationService notifications,
            BlockVisibilityService blockVisibility,
            PublisherTrustService trust,
            AuthorDirectoryService authors
    ) {
        this.reviews = reviews;
        this.places = places;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.blockVisibility = blockVisibility;
        this.trust = trust;
        this.authors = authors;
    }

    @Transactional
    public PlaceReviewResponse create(UUID userId, UUID placeId, PlaceReviewRequest request) {
        rateLimits.enforce(RateLimitRule.REVIEW_USER, "user", userId.toString());
        PlaceReviewTarget target = places.getReviewTarget(placeId);
        if (target.demo()) {
            throw new ReviewNotAllowedException();
        }
        if (reviews.existsByPlaceIdAndUserId(placeId, userId)) {
            throw new ReviewAlreadyExistsException();
        }
        if (request.rating() == null || request.rating() < 1 || request.rating() > 5) {
            throw new ReviewValidationException();
        }
        String text = request.text() == null ? "" : request.text().trim();
        if (text.length() < 10 || text.length() > 2000) {
            throw new ReviewValidationException();
        }

        PlaceReview review = new PlaceReview(
                UUID.randomUUID(),
                placeId,
                userId,
                request.rating(),
                text,
                Instant.now()
        );
        if (trust.isTrusted(userId)) {
            review.publishByTrusted(Instant.now());
        }
        try {
            reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException exception) {
            // A concurrent request from the same author hit the unique (place, user) constraint.
            throw new ReviewAlreadyExistsException();
        }
        return PlaceReviewResponse.from(review, authorFor(userId));
    }

    @Transactional(readOnly = true)
    public PlaceReviewPageResponse listPublished(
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

        long total = reviews.countVisiblePublished(
                placeId, ReviewModerationStatus.PUBLISHED, excludedAuthors);
        if (total == 0) {
            return new PlaceReviewPageResponse(List.of(), 0, null, limit, offset);
        }

        // Offset paging over a bounded window: offset is capped at 10000 and limit at 50.
        int fetchSize = offset + limit;
        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        List<PlaceReview> window = reviews.findVisiblePublished(
                placeId,
                ReviewModerationStatus.PUBLISHED,
                excludedAuthors,
                PageRequest.of(0, fetchSize, newestFirst)
        );
        List<PlaceReview> page = window.stream()
                .skip(offset)
                .limit(limit)
                .toList();
        Map<UUID, AuthorSummaryResponse> authorSummaries = authors.summariesForAuthors(
                page.stream().map(PlaceReview::getUserId).toList());
        List<PlaceReviewResponse> items = page.stream()
                .map(review -> PlaceReviewResponse.from(review, authorSummaries.get(review.getUserId())))
                .toList();

        Double rawAverage = reviews.averageVisibleRating(
                placeId, ReviewModerationStatus.PUBLISHED, excludedAuthors);
        Double averageRating = rawAverage == null
                ? null
                : BigDecimal.valueOf(rawAverage).setScale(1, RoundingMode.HALF_UP).doubleValue();

        return new PlaceReviewPageResponse(items, total, averageRating, limit, offset);
    }

    @Transactional(readOnly = true)
    public PlaceReviewResponse getMine(UUID userId, UUID placeId) {
        PlaceReviewTarget target = places.getReviewTarget(placeId);
        if (target.demo()) {
            throw new ReviewNotFoundException();
        }
        return reviews.findByPlaceIdAndUserId(placeId, userId)
                .map(review -> PlaceReviewResponse.from(review, authorFor(userId)))
                .orElseThrow(ReviewNotFoundException::new);
    }

    private AuthorSummaryResponse authorFor(UUID userId) {
        return authors.summariesForAuthors(List.of(userId)).get(userId);
    }

    @Transactional
    public Instant publish(UUID reviewId, UUID moderatorId) {
        return decide(reviewId, moderatorId, true, null, null);
    }

    @Transactional
    public Instant reject(
            UUID reviewId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (reason == null) {
            throw new ReviewValidationException();
        }
        return decide(reviewId, moderatorId, false, reason, comment);
    }

    @Transactional
    public void overturnRejection(UUID reviewId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        PlaceReview review = reviews.findForUpdate(reviewId)
                .orElseThrow(ReviewNotFoundException::new);
        if (review.getModerationStatus() != ReviewModerationStatus.REJECTED) {
            throw new ReviewConflictException();
        }
        review.publishOnAppeal(adminId, at);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<AppealTargetInfo> getAppealTarget(UUID reviewId) {
        return reviews.findById(reviewId)
                .map(review -> new AppealTargetInfo(
                        review.getId(),
                        review.getUserId(),
                        review.getModerationStatus() == ReviewModerationStatus.REJECTED,
                        review.getModeratedAt()
                ));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<ReportTargetInfo> getReportTarget(UUID reviewId) {
        return reviews.findById(reviewId)
                .map(review -> new ReportTargetInfo(
                        review.getId(),
                        review.getUserId(),
                        review.getModerationStatus() == ReviewModerationStatus.PUBLISHED
                ));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<BlockTargetInfo> getBlockTarget(UUID reviewId) {
        return reviews.findById(reviewId)
                .map(review -> new BlockTargetInfo(
                        review.getId(),
                        review.getUserId(),
                        review.getModerationStatus() == ReviewModerationStatus.PUBLISHED
                ));
    }

    @Transactional(readOnly = true)
    public Map<UUID, ReviewModerationItem> getModerationItems(Collection<UUID> reviewIds) {
        if (reviewIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, ReviewModerationItem> result = new HashMap<>();
        for (PlaceReview review : reviews.findAllById(reviewIds)) {
            result.put(review.getId(), new ReviewModerationItem(
                    review.getId(),
                    review.getPlaceId(),
                    review.getRating(),
                    review.getText(),
                    review.getModerationStatus(),
                    review.getCreatedAt()
            ));
        }
        return result;
    }

    private Instant decide(
            UUID reviewId,
            UUID moderatorId,
            boolean publish,
            ModerationRejectionReason reason,
            String comment
    ) {
        PlaceReview review = reviews.findForUpdate(reviewId)
                .orElseThrow(ReviewNotFoundException::new);
        if (review.getModerationStatus() != ReviewModerationStatus.NEEDS_REVIEW) {
            throw new ReviewConflictException();
        }
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String linkPath = "/places/" + review.getPlaceId();
        if (publish) {
            review.publish(moderatorId, at);
            notifications.notifyModerationApproved(
                    review.getUserId(),
                    ModerationTargetType.PLACE_REVIEW,
                    review.getId(),
                    linkPath
            );
        } else {
            review.reject(moderatorId, at, reason, comment);
            notifications.notifyModerationRejected(
                    review.getUserId(),
                    ModerationTargetType.PLACE_REVIEW,
                    review.getId(),
                    reason,
                    comment,
                    linkPath
            );
        }
        return at;
    }

    @Transactional(readOnly = true)
    public java.util.Optional<UUID> findPlaceId(UUID reviewId) {
        return reviews.findById(reviewId).map(PlaceReview::getPlaceId);
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidReviewFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidReviewFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidReviewFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidReviewFilterException();
        }
    }
}
