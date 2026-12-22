package com.doghood.moderation.service;

import com.doghood.community.service.CommunityPostModerationItem;
import com.doghood.community.service.CommunityPostService;
import com.doghood.lostpets.service.LostPetModerationItem;
import com.doghood.lostpets.service.LostPetReportService;
import com.doghood.moderation.api.dto.ModerationCommunityPostView;
import com.doghood.moderation.api.dto.ModerationDecisionResponse;
import com.doghood.moderation.api.dto.ModerationItemResponse;
import com.doghood.moderation.api.dto.ModerationLostPetView;
import com.doghood.moderation.api.dto.ModerationPlaceView;
import com.doghood.moderation.api.dto.ModerationQueueResponse;
import com.doghood.moderation.api.dto.ModerationReviewView;
import com.doghood.moderation.api.exception.InvalidModerationFilterException;
import com.doghood.moderation.domain.ModerationAction;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.repo.ModerationActionRepository;
import com.doghood.moderation.repo.ModerationQueueRepository;
import com.doghood.moderation.repo.ModerationQueueRepository.QueueRef;
import com.doghood.places.service.PlaceService;
import com.doghood.places.service.PlaceSuggestionModerationItem;
import com.doghood.places.service.PlaceSuggestionService;
import com.doghood.reviews.service.ReviewModerationItem;
import com.doghood.reviews.service.ReviewService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ModerationService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;

    private final ModerationQueueRepository queue;
    private final ModerationActionRepository actions;
    private final PlaceSuggestionService placeSuggestions;
    private final ReviewService reviews;
    private final LostPetReportService lostPetReports;
    private final CommunityPostService communityPosts;
    private final PlaceService places;

    public ModerationService(
            ModerationQueueRepository queue,
            ModerationActionRepository actions,
            PlaceSuggestionService placeSuggestions,
            ReviewService reviews,
            LostPetReportService lostPetReports,
            CommunityPostService communityPosts,
            PlaceService places
    ) {
        this.queue = queue;
        this.actions = actions;
        this.placeSuggestions = placeSuggestions;
        this.reviews = reviews;
        this.lostPetReports = lostPetReports;
        this.communityPosts = communityPosts;
        this.places = places;
    }

    @Transactional(readOnly = true)
    public ModerationQueueResponse queue(String typeRaw, String limitRaw, String offsetRaw) {
        ModerationTargetType type = parseType(typeRaw);
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);

        List<QueueRef> refs = queue.findQueue(type, limit, offset);
        long total = queue.countQueue(type);
        if (refs.isEmpty()) {
            return new ModerationQueueResponse(List.of(), total, limit, offset);
        }

        List<UUID> suggestionIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.PLACE_SUGGESTION)
                .map(QueueRef::id)
                .toList();
        List<UUID> reviewIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.PLACE_REVIEW)
                .map(QueueRef::id)
                .toList();
        List<UUID> lostPetIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.LOST_PET_REPORT)
                .map(QueueRef::id)
                .toList();
        List<UUID> communityPostIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.COMMUNITY_POST)
                .map(QueueRef::id)
                .toList();

        Map<UUID, PlaceSuggestionModerationItem> suggestionDetails =
                placeSuggestions.getModerationItems(suggestionIds);
        Map<UUID, ReviewModerationItem> reviewDetails = reviews.getModerationItems(reviewIds);
        Map<UUID, String> placeNames = places.getPlaceNames(
                reviewDetails.values().stream().map(ReviewModerationItem::placeId).distinct().toList());
        Map<UUID, LostPetModerationItem> lostPetDetails =
                lostPetReports.getModerationItems(lostPetIds);
        Map<UUID, CommunityPostModerationItem> communityPostDetails =
                communityPosts.getModerationItems(communityPostIds);

        List<ModerationItemResponse> items = new ArrayList<>();
        for (QueueRef ref : refs) {
            switch (ref.type()) {
                case PLACE_SUGGESTION -> {
                    PlaceSuggestionModerationItem suggestion = suggestionDetails.get(ref.id());
                    if (suggestion == null) {
                        continue;
                    }
                    ModerationPlaceView placeView = new ModerationPlaceView(
                            suggestion.placeId(),
                            suggestion.category(),
                            suggestion.name(),
                            suggestion.address(),
                            suggestion.lat(),
                            suggestion.lon(),
                            suggestion.description(),
                            suggestion.visitingRules(),
                            suggestion.phone(),
                            suggestion.website(),
                            suggestion.openingHours()
                    );
                    items.add(new ModerationItemResponse(
                            ModerationTargetType.PLACE_SUGGESTION,
                            suggestion.suggestionId(),
                            suggestion.createdAt(),
                            placeView,
                            null,
                            null,
                            null
                    ));
                }
                case PLACE_REVIEW -> {
                    ReviewModerationItem review = reviewDetails.get(ref.id());
                    if (review == null) {
                        continue;
                    }
                    ModerationReviewView reviewView = new ModerationReviewView(
                            review.id(),
                            review.placeId(),
                            placeNames.getOrDefault(review.placeId(), "Место"),
                            review.rating(),
                            review.text(),
                            review.createdAt()
                    );
                    items.add(new ModerationItemResponse(
                            ModerationTargetType.PLACE_REVIEW,
                            review.id(),
                            review.createdAt(),
                            null,
                            reviewView,
                            null,
                            null
                    ));
                }
                case LOST_PET_REPORT -> {
                    LostPetModerationItem report = lostPetDetails.get(ref.id());
                    if (report == null) {
                        continue;
                    }
                    ModerationLostPetView lostPetView = new ModerationLostPetView(
                            report.id(),
                            report.reportType(),
                            report.petName(),
                            report.description(),
                            report.approximateArea(),
                            report.approxLat(),
                            report.approxLon(),
                            report.cityName()
                    );
                    items.add(new ModerationItemResponse(
                            ModerationTargetType.LOST_PET_REPORT,
                            report.id(),
                            report.createdAt(),
                            null,
                            null,
                            lostPetView,
                            null
                    ));
                }
                case COMMUNITY_POST -> {
                    CommunityPostModerationItem post = communityPostDetails.get(ref.id());
                    if (post == null) {
                        continue;
                    }
                    ModerationCommunityPostView postView = new ModerationCommunityPostView(
                            post.id(),
                            post.body(),
                            post.cityName()
                    );
                    items.add(new ModerationItemResponse(
                            ModerationTargetType.COMMUNITY_POST,
                            post.id(),
                            post.createdAt(),
                            null,
                            null,
                            null,
                            postView
                    ));
                }
            }
        }
        return new ModerationQueueResponse(items, total, limit, offset);
    }

    @Transactional
    public ModerationDecisionResponse approvePlaceSuggestion(UUID suggestionId, UUID moderatorId) {
        Instant at = placeSuggestions.approve(suggestionId, moderatorId);
        record(moderatorId, ModerationActionType.PLACE_APPROVED,
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, "APPROVED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectPlaceSuggestion(UUID suggestionId, UUID moderatorId) {
        Instant at = placeSuggestions.reject(suggestionId, moderatorId);
        record(moderatorId, ModerationActionType.PLACE_REJECTED,
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveReview(UUID reviewId, UUID moderatorId) {
        Instant at = reviews.publish(reviewId, moderatorId);
        record(moderatorId, ModerationActionType.REVIEW_PUBLISHED,
                ModerationTargetType.PLACE_REVIEW, reviewId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_REVIEW, reviewId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectReview(UUID reviewId, UUID moderatorId) {
        Instant at = reviews.reject(reviewId, moderatorId);
        record(moderatorId, ModerationActionType.REVIEW_REJECTED,
                ModerationTargetType.PLACE_REVIEW, reviewId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_REVIEW, reviewId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveLostPetReport(UUID reportId, UUID moderatorId) {
        Instant at = lostPetReports.approve(reportId, moderatorId);
        record(moderatorId, ModerationActionType.LOST_PET_APPROVED,
                ModerationTargetType.LOST_PET_REPORT, reportId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.LOST_PET_REPORT, reportId, "ACTIVE", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectLostPetReport(UUID reportId, UUID moderatorId) {
        Instant at = lostPetReports.reject(reportId, moderatorId);
        record(moderatorId, ModerationActionType.LOST_PET_REJECTED,
                ModerationTargetType.LOST_PET_REPORT, reportId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.LOST_PET_REPORT, reportId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveCommunityPost(UUID postId, UUID moderatorId) {
        Instant at = communityPosts.publish(postId, moderatorId);
        record(moderatorId, ModerationActionType.COMMUNITY_POST_PUBLISHED,
                ModerationTargetType.COMMUNITY_POST, postId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.COMMUNITY_POST, postId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectCommunityPost(UUID postId, UUID moderatorId) {
        Instant at = communityPosts.reject(postId, moderatorId);
        record(moderatorId, ModerationActionType.COMMUNITY_POST_REJECTED,
                ModerationTargetType.COMMUNITY_POST, postId, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.COMMUNITY_POST, postId, "REJECTED", at);
    }

    private void record(
            UUID moderatorId,
            ModerationActionType action,
            ModerationTargetType targetType,
            UUID targetId,
            Instant at
    ) {
        actions.save(new ModerationAction(
                UUID.randomUUID(),
                moderatorId,
                action,
                targetType,
                targetId,
                at
        ));
    }

    private static ModerationTargetType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ModerationTargetType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidModerationFilterException();
        }
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidModerationFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidModerationFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidModerationFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidModerationFilterException();
        }
    }
}
