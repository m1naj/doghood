package com.doghood.moderation.service;

import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.community.service.CommunityCommentModerationItem;
import com.doghood.community.service.CommunityCommentService;
import com.doghood.community.service.CommunityPostModerationItem;
import com.doghood.community.service.CommunityPostService;
import com.doghood.lostpets.service.LostPetModerationItem;
import com.doghood.lostpets.service.LostPetReportService;
import com.doghood.moderation.api.dto.ModerationCommunityPostView;
import com.doghood.moderation.api.dto.ModerationCommentView;
import com.doghood.moderation.api.dto.ModerationDecisionResponse;
import com.doghood.moderation.api.dto.ModerationItemResponse;
import com.doghood.moderation.api.dto.ModerationLostPetView;
import com.doghood.moderation.api.dto.ModerationPlaceCommentView;
import com.doghood.moderation.api.dto.ModerationPlacePhotoView;
import com.doghood.moderation.api.dto.ModerationPlaceView;
import com.doghood.moderation.api.dto.ModerationQueueResponse;
import com.doghood.moderation.api.dto.ModerationReviewView;
import com.doghood.moderation.api.exception.InvalidModerationFilterException;
import com.doghood.moderation.api.exception.ModerationValidationException;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.repo.ModerationQueueRepository;
import com.doghood.moderation.repo.ModerationQueueRepository.QueueRef;
import com.doghood.placecomments.service.PlaceCommentModerationItem;
import com.doghood.placecomments.service.PlaceCommentService;
import com.doghood.placephotos.service.PlacePhotoModerationItem;
import com.doghood.placephotos.service.PlacePhotoService;
import com.doghood.places.service.PlaceService;
import com.doghood.places.service.PlaceSuggestionModerationItem;
import com.doghood.places.service.PlaceSuggestionService;
import com.doghood.reviews.service.ReviewModerationItem;
import com.doghood.reviews.service.ReviewService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
    private final AuditLogService audit;
    private final PlaceSuggestionService placeSuggestions;
    private final ReviewService reviews;
    private final PlaceCommentService placeComments;
    private final PlacePhotoService placePhotos;
    private final LostPetReportService lostPetReports;
    private final CommunityPostService communityPosts;
    private final CommunityCommentService communityComments;
    private final PlaceService places;
    private final Duration slaDuration;

    public ModerationService(
            ModerationQueueRepository queue,
            AuditLogService audit,
            PlaceSuggestionService placeSuggestions,
            ReviewService reviews,
            PlaceCommentService placeComments,
            PlacePhotoService placePhotos,
            LostPetReportService lostPetReports,
            CommunityPostService communityPosts,
            CommunityCommentService communityComments,
            PlaceService places,
            @Value("${doghood.moderation.sla-hours:24}") long slaHours
    ) {
        if (slaHours < 1 || slaHours > 168) {
            throw new IllegalArgumentException("doghood.moderation.sla-hours must be between 1 and 168");
        }
        this.queue = queue;
        this.audit = audit;
        this.placeSuggestions = placeSuggestions;
        this.reviews = reviews;
        this.placeComments = placeComments;
        this.placePhotos = placePhotos;
        this.lostPetReports = lostPetReports;
        this.communityPosts = communityPosts;
        this.communityComments = communityComments;
        this.places = places;
        this.slaDuration = Duration.ofHours(slaHours);
    }

    @Transactional(readOnly = true)
    public ModerationQueueResponse queue(String typeRaw, String limitRaw, String offsetRaw) {
        ModerationTargetType type = parseType(typeRaw);
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);
        Instant now = Instant.now();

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
        List<UUID> placeCommentIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.PLACE_COMMENT)
                .map(QueueRef::id)
                .toList();
        List<UUID> placePhotoIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.PLACE_PHOTO)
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
        List<UUID> communityCommentIds = refs.stream()
                .filter(ref -> ref.type() == ModerationTargetType.COMMUNITY_COMMENT)
                .map(QueueRef::id)
                .toList();

        Map<UUID, PlaceSuggestionModerationItem> suggestionDetails =
                placeSuggestions.getModerationItems(suggestionIds);
        Map<UUID, ReviewModerationItem> reviewDetails = reviews.getModerationItems(reviewIds);
        Map<UUID, PlaceCommentModerationItem> placeCommentDetails =
                placeComments.getModerationItems(placeCommentIds);
        Map<UUID, PlacePhotoModerationItem> placePhotoDetails =
                placePhotos.getModerationItems(placePhotoIds);
        Map<UUID, String> placeNames = places.getPlaceNames(
                java.util.stream.Stream.of(
                                reviewDetails.values().stream().map(ReviewModerationItem::placeId),
                                placeCommentDetails.values().stream().map(PlaceCommentModerationItem::placeId),
                                placePhotoDetails.values().stream().map(PlacePhotoModerationItem::placeId))
                        .flatMap(stream -> stream)
                        .distinct()
                        .toList());
        Map<UUID, LostPetModerationItem> lostPetDetails =
                lostPetReports.getModerationItems(lostPetIds);
        Map<UUID, CommunityPostModerationItem> communityPostDetails =
                communityPosts.getModerationItems(communityPostIds);

        Map<UUID, CommunityCommentModerationItem> communityCommentDetails =
                communityComments.getModerationItems(communityCommentIds);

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
                            suggestion.openingHours(),
                            suggestion.sourceName(),
                            suggestion.sourceReference()
                    );
                    items.add(item(
                            ModerationTargetType.PLACE_SUGGESTION,
                            suggestion.suggestionId(),
                            suggestion.createdAt(),
                            now,
                            placeView,
                            null,
                            null,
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
                    items.add(item(
                            ModerationTargetType.PLACE_REVIEW,
                            review.id(),
                            review.createdAt(),
                            now,
                            null,
                            reviewView,
                            null,
                            null,
                            null,
                            null
                    ));
                }
                case PLACE_COMMENT -> {
                    PlaceCommentModerationItem comment = placeCommentDetails.get(ref.id());
                    if (comment == null) {
                        continue;
                    }
                    ModerationPlaceCommentView commentView = new ModerationPlaceCommentView(
                            comment.id(),
                            comment.placeId(),
                            placeNames.getOrDefault(comment.placeId(), "Место"),
                            comment.body()
                    );
                    items.add(item(
                            ModerationTargetType.PLACE_COMMENT,
                            comment.id(),
                            comment.createdAt(),
                            now,
                            null,
                            null,
                            null,
                            null,
                            null,
                            commentView
                    ));
                }
                case PLACE_PHOTO -> {
                    PlacePhotoModerationItem photo = placePhotoDetails.get(ref.id());
                    if (photo == null) {
                        continue;
                    }
                    ModerationPlacePhotoView photoView = new ModerationPlacePhotoView(
                            photo.id(),
                            photo.placeId(),
                            placeNames.getOrDefault(photo.placeId(), "Место"),
                            photo.photo()
                    );
                    items.add(itemWithPhoto(
                            photo.id(),
                            photo.createdAt(),
                            now,
                            photoView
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
                            report.cityName(),
                            report.photo()
                    );
                    items.add(item(
                            ModerationTargetType.LOST_PET_REPORT,
                            report.id(),
                            report.createdAt(),
                            now,
                            null,
                            null,
                            lostPetView,
                            null,
                            null,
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
                            post.cityName(),
                            post.photos()
                    );
                    items.add(item(
                            ModerationTargetType.COMMUNITY_POST,
                            post.id(),
                            post.createdAt(),
                            now,
                            null,
                            null,
                            null,
                            postView,
                            null,
                            null
                    ));
                }
                case COMMUNITY_COMMENT -> {
                    CommunityCommentModerationItem comment = communityCommentDetails.get(ref.id());
                    if (comment == null) {
                        continue;
                    }
                    ModerationCommentView commentView = new ModerationCommentView(
                            comment.id(),
                            comment.postId(),
                            comment.postPreview(),
                            comment.body(),
                            comment.photos()
                    );
                    items.add(item(
                            ModerationTargetType.COMMUNITY_COMMENT,
                            comment.id(),
                            comment.createdAt(),
                            now,
                            null,
                            null,
                            null,
                            null,
                            commentView,
                            null
                    ));
                }
                case USER, CONTENT_REPORT, QUARANTINE_FILE -> {
                    // Not part of the publication queue.
                }
            }
        }
        return new ModerationQueueResponse(items, total, limit, offset);
    }

    @Transactional
    public ModerationDecisionResponse approvePlaceSuggestion(UUID suggestionId, UUID moderatorId) {
        Instant at = placeSuggestions.approve(suggestionId, moderatorId);
        audit.record(moderatorId, ModerationActionType.PLACE_APPROVED,
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, "APPROVED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectPlaceSuggestion(
            UUID suggestionId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = placeSuggestions.reject(suggestionId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.PLACE_REJECTED,
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_SUGGESTION, suggestionId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveReview(UUID reviewId, UUID moderatorId) {
        Instant at = reviews.publish(reviewId, moderatorId);
        audit.record(moderatorId, ModerationActionType.REVIEW_PUBLISHED,
                ModerationTargetType.PLACE_REVIEW, reviewId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_REVIEW, reviewId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectReview(
            UUID reviewId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = reviews.reject(reviewId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.REVIEW_REJECTED,
                ModerationTargetType.PLACE_REVIEW, reviewId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_REVIEW, reviewId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveLostPetReport(UUID reportId, UUID moderatorId) {
        Instant at = lostPetReports.approve(reportId, moderatorId);
        audit.record(moderatorId, ModerationActionType.LOST_PET_APPROVED,
                ModerationTargetType.LOST_PET_REPORT, reportId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.LOST_PET_REPORT, reportId, "ACTIVE", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectLostPetReport(
            UUID reportId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = lostPetReports.reject(reportId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.LOST_PET_REJECTED,
                ModerationTargetType.LOST_PET_REPORT, reportId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.LOST_PET_REPORT, reportId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveCommunityPost(UUID postId, UUID moderatorId) {
        Instant at = communityPosts.publish(postId, moderatorId);
        audit.record(moderatorId, ModerationActionType.COMMUNITY_POST_PUBLISHED,
                ModerationTargetType.COMMUNITY_POST, postId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.COMMUNITY_POST, postId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectCommunityPost(
            UUID postId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = communityPosts.reject(postId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.COMMUNITY_POST_REJECTED,
                ModerationTargetType.COMMUNITY_POST, postId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.COMMUNITY_POST, postId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approvePlaceComment(UUID commentId, UUID moderatorId) {
        Instant at = placeComments.publish(commentId, moderatorId);
        audit.record(moderatorId, ModerationActionType.PLACE_COMMENT_PUBLISHED,
                ModerationTargetType.PLACE_COMMENT, commentId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_COMMENT, commentId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectPlaceComment(
            UUID commentId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = placeComments.reject(commentId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.PLACE_COMMENT_REJECTED,
                ModerationTargetType.PLACE_COMMENT, commentId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_COMMENT, commentId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approvePlacePhoto(UUID photoId, UUID moderatorId) {
        Instant at = placePhotos.publish(photoId, moderatorId);
        audit.record(moderatorId, ModerationActionType.PLACE_PHOTO_PUBLISHED,
                ModerationTargetType.PLACE_PHOTO, photoId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_PHOTO, photoId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectPlacePhoto(
            UUID photoId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = placePhotos.reject(photoId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.PLACE_PHOTO_REJECTED,
                ModerationTargetType.PLACE_PHOTO, photoId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.PLACE_PHOTO, photoId, "REJECTED", at);
    }

    @Transactional
    public ModerationDecisionResponse approveCommunityComment(UUID commentId, UUID moderatorId) {
        Instant at = communityComments.publish(commentId, moderatorId);
        audit.record(moderatorId, ModerationActionType.COMMUNITY_COMMENT_PUBLISHED,
                ModerationTargetType.COMMUNITY_COMMENT, commentId, null, at);
        return new ModerationDecisionResponse(
                ModerationTargetType.COMMUNITY_COMMENT, commentId, "PUBLISHED", at);
    }

    @Transactional
    public ModerationDecisionResponse rejectCommunityComment(
            UUID commentId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        String normalizedComment = normalizeRejectRequest(reason, comment);
        Instant at = communityComments.reject(commentId, moderatorId, reason, normalizedComment);
        audit.record(moderatorId, ModerationActionType.COMMUNITY_COMMENT_REJECTED,
                ModerationTargetType.COMMUNITY_COMMENT, commentId, "reason=" + reason.name(), at);
        return new ModerationDecisionResponse(
                ModerationTargetType.COMMUNITY_COMMENT, commentId, "REJECTED", at);
    }

    public static String normalizeComment(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() < 3 || trimmed.length() > 500) {
            throw new ModerationValidationException();
        }
        return trimmed;
    }

    private static String normalizeRejectRequest(ModerationRejectionReason reason, String comment) {
        if (reason == null) {
            throw new ModerationValidationException();
        }
        return normalizeComment(comment);
    }

    private ModerationItemResponse item(
            ModerationTargetType type,
            UUID id,
            Instant createdAt,
            Instant now,
            ModerationPlaceView place,
            ModerationReviewView review,
            ModerationLostPetView lostPet,
            ModerationCommunityPostView communityPost,
            ModerationCommentView communityComment,
            ModerationPlaceCommentView placeComment
    ) {
        Instant slaDueAt = createdAt.plus(slaDuration).truncatedTo(ChronoUnit.MICROS);
        return new ModerationItemResponse(
                type,
                id,
                createdAt,
                place,
                review,
                lostPet,
                communityPost,
                communityComment,
                placeComment,
                null,
                slaDueAt,
                now.isAfter(slaDueAt)
        );
    }

    private ModerationItemResponse itemWithPhoto(
            UUID id,
            Instant createdAt,
            Instant now,
            ModerationPlacePhotoView placePhoto
    ) {
        Instant slaDueAt = createdAt.plus(slaDuration).truncatedTo(ChronoUnit.MICROS);
        return new ModerationItemResponse(
                ModerationTargetType.PLACE_PHOTO,
                id,
                createdAt,
                null,
                null,
                null,
                null,
                null,
                null,
                placePhoto,
                slaDueAt,
                now.isAfter(slaDueAt)
        );
    }

    private static ModerationTargetType parseType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            ModerationTargetType type = ModerationTargetType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            if (type != ModerationTargetType.PLACE_SUGGESTION
                    && type != ModerationTargetType.PLACE_REVIEW
                    && type != ModerationTargetType.PLACE_COMMENT
                    && type != ModerationTargetType.PLACE_PHOTO
                    && type != ModerationTargetType.LOST_PET_REPORT
                    && type != ModerationTargetType.COMMUNITY_POST
                    && type != ModerationTargetType.COMMUNITY_COMMENT) {
                throw new InvalidModerationFilterException();
            }
            return type;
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
