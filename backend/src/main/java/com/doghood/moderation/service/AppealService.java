package com.doghood.moderation.service;

import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.community.service.CommunityCommentService;
import com.doghood.community.service.CommunityPostService;
import com.doghood.lostpets.service.LostPetReportService;
import com.doghood.moderation.api.dto.AppealResponse;
import com.doghood.moderation.api.dto.CreateAppealRequest;
import com.doghood.moderation.api.exception.AppealAlreadyExistsException;
import com.doghood.moderation.api.exception.AppealConflictException;
import com.doghood.moderation.api.exception.AppealNotAllowedException;
import com.doghood.moderation.api.exception.AppealNotFoundException;
import com.doghood.moderation.api.exception.AppealTargetNotFoundException;
import com.doghood.moderation.api.exception.AppealWindowExpiredException;
import com.doghood.moderation.api.exception.InvalidAppealRequestException;
import com.doghood.moderation.domain.AppealStatus;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationAppeal;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.repo.ModerationAppealRepository;
import com.doghood.notifications.service.NotificationService;
import com.doghood.placecomments.service.PlaceCommentService;
import com.doghood.placephotos.service.PlacePhotoService;
import com.doghood.places.service.PlaceSuggestionService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.reviews.service.ReviewService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AppealService {

    private final ModerationAppealRepository appeals;
    private final PlaceSuggestionService placeSuggestions;
    private final ReviewService reviews;
    private final PlaceCommentService placeComments;
    private final PlacePhotoService placePhotos;
    private final LostPetReportService lostPetReports;
    private final CommunityPostService communityPosts;
    private final CommunityCommentService communityComments;
    private final AuditLogService audit;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final long windowDays;

    public AppealService(
            ModerationAppealRepository appeals,
            PlaceSuggestionService placeSuggestions,
            ReviewService reviews,
            PlaceCommentService placeComments,
            PlacePhotoService placePhotos,
            LostPetReportService lostPetReports,
            CommunityPostService communityPosts,
            CommunityCommentService communityComments,
            AuditLogService audit,
            RateLimitService rateLimits,
            NotificationService notifications,
            @Value("${doghood.moderation.appeal-window-days:14}") long windowDays
    ) {
        if (windowDays < 1 || windowDays > 90) {
            throw new IllegalArgumentException("doghood.moderation.appeal-window-days must be between 1 and 90");
        }
        this.appeals = appeals;
        this.placeSuggestions = placeSuggestions;
        this.reviews = reviews;
        this.placeComments = placeComments;
        this.placePhotos = placePhotos;
        this.lostPetReports = lostPetReports;
        this.communityPosts = communityPosts;
        this.communityComments = communityComments;
        this.audit = audit;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.windowDays = windowDays;
    }

    @Transactional
    public AppealResponse submit(UUID userId, CreateAppealRequest request) {
        rateLimits.enforce(RateLimitRule.APPEAL_USER, "user", userId.toString());
        ModerationTargetType targetType = requirePublicationType(request.targetType());
        UUID targetId = request.targetId();
        if (targetId == null) {
            throw new InvalidAppealRequestException();
        }
        String text = request.text() == null ? "" : request.text().trim();
        if (text.length() < 10 || text.length() > 1000) {
            throw new InvalidAppealRequestException();
        }

        Instant now = Instant.now();
        AppealTargetInfo target = findTarget(targetType, targetId)
                .orElseThrow(AppealTargetNotFoundException::new);
        if (!target.authorId().equals(userId)) {
            // Foreign and missing publications are indistinguishable to the caller.
            throw new AppealTargetNotFoundException();
        }
        if (!target.rejected()) {
            throw new AppealNotAllowedException();
        }
        if (target.rejectedAt() == null
                || now.isAfter(target.rejectedAt().plus(windowDays, ChronoUnit.DAYS))) {
            throw new AppealWindowExpiredException();
        }
        if (appeals.existsByTargetTypeAndTargetId(targetType, targetId)) {
            throw new AppealAlreadyExistsException();
        }

        ModerationAppeal appeal = new ModerationAppeal(
                UUID.randomUUID(),
                targetType,
                targetId,
                userId,
                text,
                now
        );
        try {
            appeals.saveAndFlush(appeal);
        } catch (DataIntegrityViolationException exception) {
            throw new AppealAlreadyExistsException();
        }
        return AppealResponse.from(appeal);
    }

    @Transactional(readOnly = true)
    public List<AppealResponse> listMine(UUID userId) {
        return appeals.findAllByAppellantIdOrderByCreatedAtDescIdDesc(userId)
                .stream()
                .map(AppealResponse::from)
                .toList();
    }

    /**
     * ADMIN-only decision: UPHELD keeps the rejection; OVERTURNED publishes the
     * publication through its owning service and records an audit entry.
     */
    @Transactional
    public AppealResponse decide(UUID adminId, UUID appealId, boolean overturn, String rawNote) {
        String note = normalizeNote(rawNote);
        ModerationAppeal appeal = appeals.findForUpdate(appealId)
                .orElseThrow(AppealNotFoundException::new);
        if (appeal.getStatus() != AppealStatus.SUBMITTED) {
            throw new AppealConflictException();
        }
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (overturn) {
            overturnPublication(appeal.getTargetType(), appeal.getTargetId(), adminId, at);
            appeal.overturn(adminId, at, note);
        } else {
            appeal.uphold(adminId, at, note);
        }
        audit.record(
                adminId,
                auditAction(appeal.getTargetType(), overturn),
                appeal.getTargetType(),
                appeal.getTargetId(),
                "appealId=" + appeal.getId(),
                at
        );
        notifications.notifyAppealDecided(
                appeal.getAppellantId(),
                appeal.getTargetType(),
                appeal.getTargetId(),
                overturn,
                note,
                appealLink(appeal.getTargetType(), appeal.getTargetId())
        );
        return AppealResponse.from(appeal);
    }

    private String appealLink(ModerationTargetType targetType, UUID targetId) {
        return switch (targetType) {
            case PLACE_SUGGESTION -> "/places/suggest";
            case PLACE_REVIEW -> reviews.findPlaceId(targetId)
                    .map(placeId -> "/places/" + placeId)
                    .orElse("/map");
            case PLACE_COMMENT -> placeComments.findPlaceId(targetId)
                    .map(placeId -> "/places/" + placeId)
                    .orElse("/map");
            case PLACE_PHOTO -> placePhotos.findPlaceId(targetId)
                    .map(placeId -> "/places/" + placeId)
                    .orElse("/map");
            case LOST_PET_REPORT -> "/lost-pets";
            case COMMUNITY_POST, COMMUNITY_COMMENT -> "/community";
            case USER, CONTENT_REPORT, QUARANTINE_FILE -> "/notifications";
        };
    }

    private void overturnPublication(
            ModerationTargetType targetType,
            UUID targetId,
            UUID adminId,
            Instant at
    ) {
        switch (targetType) {
            case PLACE_SUGGESTION -> placeSuggestions.overturnRejection(targetId, adminId, at);
            case PLACE_REVIEW -> reviews.overturnRejection(targetId, adminId, at);
            case PLACE_COMMENT -> placeComments.overturnRejection(targetId, adminId, at);
            case PLACE_PHOTO -> placePhotos.overturnRejection(targetId, adminId, at);
            case LOST_PET_REPORT -> lostPetReports.overturnRejection(targetId, adminId, at);
            case COMMUNITY_POST -> communityPosts.overturnRejection(targetId, adminId, at);
            case COMMUNITY_COMMENT -> communityComments.overturnRejection(targetId, adminId, at);
            case USER, CONTENT_REPORT, QUARANTINE_FILE -> throw new InvalidAppealRequestException();
        }
    }

    private Optional<AppealTargetInfo> findTarget(ModerationTargetType targetType, UUID targetId) {
        return switch (targetType) {
            case PLACE_SUGGESTION -> placeSuggestions.getAppealTarget(targetId);
            case PLACE_REVIEW -> reviews.getAppealTarget(targetId);
            case PLACE_COMMENT -> placeComments.getAppealTarget(targetId);
            case PLACE_PHOTO -> placePhotos.getAppealTarget(targetId);
            case LOST_PET_REPORT -> lostPetReports.getAppealTarget(targetId);
            case COMMUNITY_POST -> communityPosts.getAppealTarget(targetId);
            case COMMUNITY_COMMENT -> communityComments.getAppealTarget(targetId);
            case USER, CONTENT_REPORT, QUARANTINE_FILE -> Optional.empty();
        };
    }

    private static ModerationTargetType requirePublicationType(ModerationTargetType type) {
        if (type == null
                || type == ModerationTargetType.USER
                || type == ModerationTargetType.CONTENT_REPORT
                || type == ModerationTargetType.QUARANTINE_FILE) {
            throw new InvalidAppealRequestException();
        }
        return type;
    }

    private static String normalizeNote(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() < 3 || trimmed.length() > 500) {
            throw new InvalidAppealRequestException();
        }
        return trimmed;
    }

    private static ModerationActionType auditAction(ModerationTargetType type, boolean overturn) {
        return switch (type) {
            case PLACE_SUGGESTION -> overturn
                    ? ModerationActionType.PLACE_APPEAL_OVERTURNED
                    : ModerationActionType.PLACE_APPEAL_UPHELD;
            case PLACE_REVIEW -> overturn
                    ? ModerationActionType.REVIEW_APPEAL_OVERTURNED
                    : ModerationActionType.REVIEW_APPEAL_UPHELD;
            case PLACE_COMMENT -> overturn
                    ? ModerationActionType.PLACE_COMMENT_APPEAL_OVERTURNED
                    : ModerationActionType.PLACE_COMMENT_APPEAL_UPHELD;
            case PLACE_PHOTO -> overturn
                    ? ModerationActionType.PLACE_PHOTO_APPEAL_OVERTURNED
                    : ModerationActionType.PLACE_PHOTO_APPEAL_UPHELD;
            case LOST_PET_REPORT -> overturn
                    ? ModerationActionType.LOST_PET_APPEAL_OVERTURNED
                    : ModerationActionType.LOST_PET_APPEAL_UPHELD;
            case COMMUNITY_POST -> overturn
                    ? ModerationActionType.COMMUNITY_POST_APPEAL_OVERTURNED
                    : ModerationActionType.COMMUNITY_POST_APPEAL_UPHELD;
            case COMMUNITY_COMMENT -> overturn
                    ? ModerationActionType.COMMUNITY_COMMENT_APPEAL_OVERTURNED
                    : ModerationActionType.COMMUNITY_COMMENT_APPEAL_UPHELD;
            case USER, CONTENT_REPORT, QUARANTINE_FILE -> throw new InvalidAppealRequestException();
        };
    }
}
