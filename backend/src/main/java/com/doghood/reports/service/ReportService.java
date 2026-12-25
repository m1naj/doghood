package com.doghood.reports.service;

import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.community.service.CommunityCommentService;
import com.doghood.community.service.CommunityPostService;
import com.doghood.lostpets.service.LostPetReportService;
import com.doghood.pets.service.DogService;
import com.doghood.placecomments.service.PlaceCommentService;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.service.AuditLogService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.reports.api.dto.CreateReportRequest;
import com.doghood.reports.api.dto.ReportDecisionResponse;
import com.doghood.reports.api.dto.ReportResponse;
import com.doghood.reports.api.exception.InvalidReportRequestException;
import com.doghood.reports.api.exception.ReportAlreadyExistsException;
import com.doghood.reports.api.exception.ReportConflictException;
import com.doghood.reports.api.exception.ReportNotFoundException;
import com.doghood.reports.api.exception.ReportOwnContentException;
import com.doghood.reports.api.exception.ReportTargetNotFoundException;
import com.doghood.reports.domain.ContentReport;
import com.doghood.reports.domain.ReportReason;
import com.doghood.reports.domain.ReportStatus;
import com.doghood.reports.domain.ReportTargetType;
import com.doghood.reports.repo.ContentReportRepository;
import com.doghood.reviews.service.ReviewService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
public class ReportService {

    private final ContentReportRepository reports;
    private final ReviewService reviews;
    private final LostPetReportService lostPetReports;
    private final CommunityPostService communityPosts;
    private final CommunityCommentService communityComments;
    private final PlaceCommentService placeComments;
    private final DogService dogs;
    private final AuditLogService audit;
    private final RateLimitService rateLimits;

    public ReportService(
            ContentReportRepository reports,
            ReviewService reviews,
            LostPetReportService lostPetReports,
            CommunityPostService communityPosts,
            CommunityCommentService communityComments,
            PlaceCommentService placeComments,
            DogService dogs,
            AuditLogService audit,
            RateLimitService rateLimits
    ) {
        this.reports = reports;
        this.reviews = reviews;
        this.lostPetReports = lostPetReports;
        this.communityPosts = communityPosts;
        this.communityComments = communityComments;
        this.placeComments = placeComments;
        this.dogs = dogs;
        this.audit = audit;
        this.rateLimits = rateLimits;
    }

    @Transactional
    public ReportResponse submit(UUID reporterId, CreateReportRequest request) {
        rateLimits.enforce(RateLimitRule.REPORT_USER, "user", reporterId.toString());
        if (request.targetType() == null || request.targetId() == null || request.reason() == null) {
            throw new InvalidReportRequestException();
        }
        String comment = normalizeComment(request.comment());
        if (request.reason() == ReportReason.OTHER && comment == null) {
            throw new InvalidReportRequestException();
        }

        ReportTargetInfo target = findTarget(request.targetType(), request.targetId())
                .orElseThrow(ReportTargetNotFoundException::new);
        if (!target.reportable()) {
            throw new ReportTargetNotFoundException();
        }
        if (target.authorId().equals(reporterId)) {
            throw new ReportOwnContentException();
        }
        if (reports.existsByReporterIdAndTargetTypeAndTargetId(
                reporterId, request.targetType(), request.targetId())) {
            throw new ReportAlreadyExistsException();
        }

        ContentReport report = new ContentReport(
                UUID.randomUUID(),
                reporterId,
                request.targetType(),
                request.targetId(),
                request.reason(),
                comment,
                Instant.now()
        );
        try {
            reports.saveAndFlush(report);
        } catch (DataIntegrityViolationException exception) {
            throw new ReportAlreadyExistsException();
        }
        return ReportResponse.from(report);
    }

    @Transactional
    public ReportDecisionResponse resolve(UUID adminId, UUID reportId, String rawNote) {
        return decide(adminId, reportId, rawNote, true);
    }

    @Transactional
    public ReportDecisionResponse dismiss(UUID adminId, UUID reportId, String rawNote) {
        return decide(adminId, reportId, rawNote, false);
    }

    private ReportDecisionResponse decide(UUID adminId, UUID reportId, String rawNote, boolean resolved) {
        String note = normalizeNote(rawNote);
        ContentReport report = reports.findForUpdate(reportId)
                .orElseThrow(ReportNotFoundException::new);
        if (report.getStatus() != ReportStatus.OPEN) {
            throw new ReportConflictException();
        }
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (resolved) {
            report.resolve(adminId, at, note);
        } else {
            report.dismiss(adminId, at, note);
        }
        audit.record(
                adminId,
                resolved ? ModerationActionType.REPORT_RESOLVED : ModerationActionType.REPORT_DISMISSED,
                ModerationTargetType.CONTENT_REPORT,
                report.getId(),
                null,
                at
        );
        return new ReportDecisionResponse(report.getId(), report.getStatus(), at);
    }

    private Optional<ReportTargetInfo> findTarget(ReportTargetType type, UUID targetId) {
        return switch (type) {
            case PLACE_REVIEW -> reviews.getReportTarget(targetId);
            case PLACE_COMMENT -> placeComments.getReportTarget(targetId);
            case LOST_PET_REPORT -> lostPetReports.getReportTarget(targetId);
            case COMMUNITY_POST -> communityPosts.getReportTarget(targetId);
            case COMMUNITY_COMMENT -> communityComments.getReportTarget(targetId);
            case PUBLIC_DOG_CARD -> dogs.getReportTarget(targetId);
        };
    }

    private static String normalizeComment(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() < 3 || trimmed.length() > 500) {
            throw new InvalidReportRequestException();
        }
        return trimmed;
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
            throw new InvalidReportRequestException();
        }
        return trimmed;
    }
}
