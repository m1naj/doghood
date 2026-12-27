package com.doghood.lostpets.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.api.CityRequiredException;
import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.identity.repo.CityRepository;
import com.doghood.lostpets.api.dto.LostPetDogPreview;
import com.doghood.lostpets.api.dto.LostPetReportPageResponse;
import com.doghood.lostpets.api.dto.LostPetReportRequest;
import com.doghood.lostpets.api.dto.LostPetReportResponse;
import com.doghood.lostpets.api.exception.InvalidLostPetFilterException;
import com.doghood.lostpets.api.exception.LostPetPhotoLockedException;
import com.doghood.lostpets.api.exception.LostPetPhotoNotAllowedException;
import com.doghood.lostpets.api.exception.LostPetReportAlreadyExtendedException;
import com.doghood.lostpets.api.exception.LostPetReportConflictException;
import com.doghood.lostpets.api.exception.LostPetReportContextException;
import com.doghood.lostpets.api.exception.LostPetReportNotActiveException;
import com.doghood.lostpets.api.exception.LostPetReportNotFoundException;
import com.doghood.lostpets.api.exception.LostPetReportValidationException;
import com.doghood.lostpets.domain.LostPetReport;
import com.doghood.lostpets.domain.LostPetReportStatus;
import com.doghood.lostpets.domain.LostPetReportType;
import com.doghood.lostpets.repo.LostPetReportRepository;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.owner.service.AuthorDirectoryService;
import com.doghood.pets.api.dto.DogPhotoResponse;
import com.doghood.pets.service.DogAccessService;
import com.doghood.pets.service.DogAccessService.DogAccess;
import com.doghood.pets.service.DogAccessService.DogReportPreview;
import com.doghood.pets.service.DogPhotoGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LostPetReportService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final List<UUID> NO_HIDDEN_AUTHORS =
            List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final LostPetReportRepository reports;
    private final OwnerProfileRepository profiles;
    private final CityRepository cities;
    private final DogAccessService dogs;
    private final DogPhotoGateway photos;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final LostPetReportPhotoService reportPhotos;
    private final BlockVisibilityService blockVisibility;
    private final PublisherTrustService trust;
    private final AuthorDirectoryService authors;
    private final long expiryDays;
    private final long extensionDays;

    public LostPetReportService(
            LostPetReportRepository reports,
            OwnerProfileRepository profiles,
            CityRepository cities,
            DogAccessService dogs,
            DogPhotoGateway photos,
            RateLimitService rateLimits,
            NotificationService notifications,
            LostPetReportPhotoService reportPhotos,
            BlockVisibilityService blockVisibility,
            PublisherTrustService trust,
            AuthorDirectoryService authors,
            @Value("${doghood.lost-pets.expiry-days:30}") long expiryDays,
            @Value("${doghood.lost-pets.extension-days:30}") long extensionDays
    ) {
        if (expiryDays < 1 || expiryDays > 365) {
            throw new IllegalArgumentException("doghood.lost-pets.expiry-days must be between 1 and 365");
        }
        if (extensionDays < 1 || extensionDays > 365) {
            throw new IllegalArgumentException("doghood.lost-pets.extension-days must be between 1 and 365");
        }
        this.reports = reports;
        this.profiles = profiles;
        this.cities = cities;
        this.dogs = dogs;
        this.photos = photos;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.reportPhotos = reportPhotos;
        this.blockVisibility = blockVisibility;
        this.trust = trust;
        this.authors = authors;
        this.expiryDays = expiryDays;
        this.extensionDays = extensionDays;
    }

    @Transactional
    public LostPetReportResponse create(AuthenticatedUser author, LostPetReportRequest request) {
        rateLimits.enforce(RateLimitRule.LOST_PET_USER, "user", author.userId().toString());
        City city = requireCity(author.userId());
        LostPetReportType type = parseType(request.reportType());
        String description = requiredText(request.description(), 10, 2000);
        String area = requiredText(request.approximateArea(), 2, 200);

        UUID dogId = request.dogId();
        if (type == LostPetReportType.FOUND && dogId != null) {
            throw new LostPetReportValidationException();
        }

        String petName;
        if (dogId != null) {
            DogAccess dog = dogs.requireReadAccess(author, dogId);
            petName = dog.name();
        } else {
            petName = trimToNull(request.petName());
            if (petName != null && petName.length() > 80) {
                throw new LostPetReportValidationException();
            }
        }

        Double approxLat = request.approxLat();
        Double approxLon = request.approxLon();
        if ((approxLat == null) != (approxLon == null)) {
            throw new LostPetReportValidationException();
        }
        if (approxLat != null) {
            if (!Double.isFinite(approxLat) || !Double.isFinite(approxLon)
                    || approxLat < -90.0 || approxLat > 90.0
                    || approxLon < -180.0 || approxLon > 180.0) {
                throw new LostPetReportValidationException();
            }
            approxLat = roundCoarse(approxLat);
            approxLon = roundCoarse(approxLon);
        }

        Instant eventAt = request.eventAt();
        if (eventAt == null) {
            throw new LostPetReportValidationException();
        }
        Instant now = Instant.now();
        if (eventAt.isAfter(now)) {
            throw new LostPetReportValidationException();
        }
        String contact = requiredContact(request.contact());
        LostPetReport report = new LostPetReport(
                UUID.randomUUID(),
                author.userId(),
                city.getId(),
                dogId,
                type,
                petName,
                description,
                area,
                approxLat,
                approxLon,
                eventAt,
                contact,
                now
        );
        boolean trusted = trust.isTrusted(author.userId());
        if (trusted) {
            report.publishByTrusted(now, now.plus(expiryDays, ChronoUnit.DAYS));
        }
        reports.save(report);
        if (trusted) {
            notifications.notifyLostPetPublished(report);
        }
        return toResponses(List.of(report), now, true).get(0);
    }

    /**
     * Active, non-expired reports for the requested city, or the viewer's profile
     * city when no cityId is given. Anonymous viewers must pass a public cityId.
     */
    @Transactional(readOnly = true)
    public LostPetReportPageResponse feed(
            AuthenticatedUser viewer,
            String cityIdRaw,
            String typeRaw,
            String qRaw,
            String limitRaw,
            String offsetRaw
    ) {
        City city = resolveFeedCity(viewer, cityIdRaw);
        LostPetReportType type = parseTypeFilter(typeRaw);
        String pattern = parseSearchPattern(qRaw);
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);
        Instant now = Instant.now();

        Pageable window = PageRequest.of(
                0,
                offset + limit,
                Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"))
        );
        Set<UUID> hidden = viewer == null ? Set.of() : blockVisibility.hiddenAuthorIds(viewer.userId());
        List<UUID> excludedAuthors = hidden.isEmpty() ? NO_HIDDEN_AUTHORS : new ArrayList<>(hidden);
        List<LostPetReport> rows;
        long total;
        if (type == null && pattern == null) {
            rows = reports.findVisibleFeed(
                    city.getId(), LostPetReportStatus.ACTIVE, now, excludedAuthors, window);
            total = reports.countVisibleFeed(
                    city.getId(), LostPetReportStatus.ACTIVE, now, excludedAuthors);
        } else if (type != null && pattern == null) {
            rows = reports.findVisibleFeedByType(
                    city.getId(), LostPetReportStatus.ACTIVE, type, now, excludedAuthors, window);
            total = reports.countVisibleFeedByType(
                    city.getId(), LostPetReportStatus.ACTIVE, type, now, excludedAuthors);
        } else if (type == null) {
            rows = reports.findVisibleFeedByQuery(
                    city.getId(), LostPetReportStatus.ACTIVE, now, excludedAuthors, pattern, window);
            total = reports.countVisibleFeedByQuery(
                    city.getId(), LostPetReportStatus.ACTIVE, now, excludedAuthors, pattern);
        } else {
            rows = reports.findVisibleFeedByTypeAndQuery(
                    city.getId(), LostPetReportStatus.ACTIVE, type, now, excludedAuthors, pattern, window);
            total = reports.countVisibleFeedByTypeAndQuery(
                    city.getId(), LostPetReportStatus.ACTIVE, type, now, excludedAuthors, pattern);
        }

        List<LostPetReport> page = rows.stream().skip(offset).limit(limit).toList();
        return new LostPetReportPageResponse(toResponses(page, now), total, limit, offset);
    }

    @Transactional(readOnly = true)
    public List<LostPetReportResponse> listMine(AuthenticatedUser author) {
        Instant now = Instant.now();
        return toResponses(
                reports.findAllByAuthorIdOrderByCreatedAtDescIdDesc(author.userId()), now, true);
    }

    /**
     * Public detail for published reports (including expired and closed ones).
     * Pending and rejected reports look identical to missing ones (404).
     */
    @Transactional(readOnly = true)
    public LostPetReportResponse get(AuthenticatedUser viewer, UUID reportId) {
        LostPetReport report = reports.findById(reportId)
                .filter(LostPetReport::isPubliclyReadable)
                .filter(candidate -> viewer == null
                        || !blockVisibility.hiddenAuthorIds(viewer.userId()).contains(candidate.getAuthorId()))
                .orElseThrow(LostPetReportNotFoundException::new);
        return toResponses(List.of(report), Instant.now()).get(0);
    }

    @Transactional
    public LostPetReportResponse close(AuthenticatedUser author, UUID reportId) {
        LostPetReport report = reports.findForUpdate(reportId)
                .filter(candidate -> candidate.getAuthorId().equals(author.userId()))
                .orElseThrow(LostPetReportNotFoundException::new);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!report.isActiveAt(now)) {
            throw new LostPetReportNotActiveException();
        }
        report.close(now);
        return toResponses(List.of(report), now, true).get(0);
    }

    /** One-time +30-day (configurable) extension of an active non-expired report. */
    @Transactional
    public LostPetReportResponse extend(AuthenticatedUser author, UUID reportId) {
        LostPetReport report = reports.findForUpdate(reportId)
                .filter(candidate -> candidate.getAuthorId().equals(author.userId()))
                .orElseThrow(LostPetReportNotFoundException::new);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!report.isActiveAt(now)) {
            throw new LostPetReportNotActiveException();
        }
        if (report.getExtendedAt() != null) {
            throw new LostPetReportAlreadyExtendedException();
        }
        report.extend(now, Math.toIntExact(extensionDays));
        reports.saveAndFlush(report);
        return toResponses(List.of(report), now, true).get(0);
    }

    /**
     * Uploads/replaces the optional photo of a pending report without a linked
     * dog profile (FOUND reports and LOST reports without a profile dog).
     */
    @Transactional
    public LostPetReportResponse uploadPhoto(
            AuthenticatedUser author,
            UUID reportId,
            MultipartFile file
    ) {
        LostPetReport report = requireEditableOwnReportForPhoto(author, reportId);
        reportPhotos.storePhoto(author.userId(), reportId, file);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        report.photoChanged(now);
        reports.saveAndFlush(report);
        return toResponses(List.of(report), now, true).get(0);
    }

    @Transactional
    public void removePhoto(AuthenticatedUser author, UUID reportId) {
        LostPetReport report = requireEditableOwnReportForPhoto(author, reportId);
        reportPhotos.deletePhoto(reportId);
        report.photoChanged(Instant.now().truncatedTo(ChronoUnit.MICROS));
        reports.saveAndFlush(report);
    }

    private LostPetReport requireEditableOwnReportForPhoto(AuthenticatedUser author, UUID reportId) {
        LostPetReport report = reports.findForUpdate(reportId)
                .filter(candidate -> candidate.getAuthorId().equals(author.userId()))
                .orElseThrow(LostPetReportNotFoundException::new);
        if (report.getDogId() != null) {
            throw new LostPetPhotoNotAllowedException();
        }
        boolean pending = report.getStatus() == LostPetReportStatus.NEEDS_REVIEW;
        boolean trustedAutoPublished = report.getStatus() == LostPetReportStatus.ACTIVE
                && report.isAutoPublished();
        if (!pending && !trustedAutoPublished) {
            throw new LostPetPhotoLockedException();
        }
        return report;
    }

    @Transactional(readOnly = true)
    public Map<UUID, LostPetModerationItem> getModerationItems(Collection<UUID> reportIds) {
        if (reportIds.isEmpty()) {
            return Map.of();
        }
        List<LostPetReport> found = reports.findAllById(reportIds);
        if (found.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> cityNames = cityNames(
                found.stream().map(LostPetReport::getCityId).distinct().toList());
        Map<UUID, DogPhotoResponse> photoByReport = reportPhotos.findPhotos(
                found.stream().map(LostPetReport::getId).toList());
        Map<UUID, LostPetModerationItem> result = new HashMap<>();
        for (LostPetReport report : found) {
            result.put(report.getId(), new LostPetModerationItem(
                    report.getId(),
                    report.getReportType(),
                    report.getStatus(),
                    report.getPetName(),
                    report.getDescription(),
                    report.getApproximateArea(),
                    report.getApproxLat(),
                    report.getApproxLon(),
                    report.getEventAt(),
                    report.getContact(),
                    cityNames.getOrDefault(report.getCityId(), "Город не указан"),
                    report.getCreatedAt(),
                    photoByReport.get(report.getId())
            ));
        }
        return result;
    }

    @Transactional
    public Instant approve(UUID reportId, UUID moderatorId) {
        LostPetReport report = requirePendingForModeration(reportId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        report.publish(moderatorId, at, at.plus(expiryDays, ChronoUnit.DAYS));
        notifications.notifyModerationApproved(
                report.getAuthorId(),
                ModerationTargetType.LOST_PET_REPORT,
                report.getId(),
                "/lost-pets"
        );
        notifications.notifyLostPetPublished(report);
        return at;
    }

    @Transactional
    public Instant reject(
            UUID reportId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (reason == null) {
            throw new LostPetReportValidationException();
        }
        LostPetReport report = requirePendingForModeration(reportId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        report.reject(moderatorId, at, reason, comment);
        notifications.notifyModerationRejected(
                report.getAuthorId(),
                ModerationTargetType.LOST_PET_REPORT,
                report.getId(),
                reason,
                comment,
                "/lost-pets"
        );
        return at;
    }

    @Transactional
    public void overturnRejection(UUID reportId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        LostPetReport report = reports.findForUpdate(reportId)
                .orElseThrow(LostPetReportNotFoundException::new);
        if (report.getStatus() != LostPetReportStatus.REJECTED) {
            throw new LostPetReportConflictException();
        }
        report.publishOnAppeal(adminId, at, at.plus(expiryDays, ChronoUnit.DAYS));
        notifications.notifyLostPetPublished(report);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<AppealTargetInfo> getAppealTarget(UUID reportId) {
        return reports.findById(reportId)
                .map(report -> new AppealTargetInfo(
                        report.getId(),
                        report.getAuthorId(),
                        report.getStatus() == LostPetReportStatus.REJECTED,
                        report.getModeratedAt()
                ));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<ReportTargetInfo> getReportTarget(UUID reportId) {
        return reports.findById(reportId)
                .map(report -> new ReportTargetInfo(
                        report.getId(),
                        report.getAuthorId(),
                        report.isPubliclyReadable()
                ));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<BlockTargetInfo> getBlockTarget(UUID reportId) {
        return reports.findById(reportId)
                .map(report -> new BlockTargetInfo(
                        report.getId(),
                        report.getAuthorId(),
                        report.isPubliclyReadable()
                ));
    }

    private LostPetReport requirePendingForModeration(UUID reportId) {
        LostPetReport report = reports.findForUpdate(reportId)
                .orElseThrow(LostPetReportNotFoundException::new);
        if (report.getStatus() != LostPetReportStatus.NEEDS_REVIEW) {
            throw new LostPetReportConflictException();
        }
        return report;
    }

    private City requireCity(UUID userId) {
        return profiles.findByUserId(userId)
                .filter(OwnerProfile::isOnboardingCompleted)
                .map(OwnerProfile::getCity)
                .orElseThrow(LostPetReportContextException::new);
    }

    private City resolveFeedCity(AuthenticatedUser viewer, String cityIdRaw) {
        if (cityIdRaw != null && !cityIdRaw.isBlank()) {
            UUID cityId;
            try {
                cityId = UUID.fromString(cityIdRaw.trim());
            } catch (IllegalArgumentException exception) {
                throw new InvalidLostPetFilterException();
            }
            return cities.findById(cityId)
                    .orElseThrow(InvalidLostPetFilterException::new);
        }
        if (viewer == null) {
            throw new CityRequiredException();
        }
        return requireCity(viewer.userId());
    }

    private List<LostPetReportResponse> toResponses(List<LostPetReport> rows, Instant now) {
        return toResponses(rows, now, false);
    }

    /**
     * @param includeInactiveContact true for the author's own views and moderation;
     *        public responses expose a contact only while the report is active.
     */
    private List<LostPetReportResponse> toResponses(
            List<LostPetReport> rows,
            Instant now,
            boolean includeInactiveContact
    ) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> cityNames = cityNames(
                rows.stream().map(LostPetReport::getCityId).distinct().toList());
        Set<UUID> dogIds = rows.stream()
                .map(LostPetReport::getDogId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, DogReportPreview> dogsById = dogs.findReportPreviews(dogIds);
        Map<UUID, DogPhotoResponse> reportPhotosById = reportPhotos.findPhotos(
                rows.stream().map(LostPetReport::getId).toList());
        Map<UUID, AuthorSummaryResponse> authorSummaries = authors.summariesForAuthors(
                rows.stream().map(LostPetReport::getAuthorId).toList());

        List<LostPetReportResponse> result = new ArrayList<>(rows.size());
        for (LostPetReport report : rows) {
            LostPetDogPreview dogPreview = null;
            if (report.getDogId() != null) {
                DogReportPreview preview = dogsById.get(report.getDogId());
                if (preview != null) {
                    DogPhotoResponse photo = preview.photoAttachmentId() == null
                            ? null
                            : photos.findReportPhoto(preview.id(), preview.photoAttachmentId());
                    dogPreview = new LostPetDogPreview(
                            preview.name(), preview.breed(), preview.sex(), photo);
                }
            }
            LostPetReportStatus effectiveStatus = report.effectiveStatus(now);
            String visibleContact = includeInactiveContact
                    || effectiveStatus == LostPetReportStatus.ACTIVE
                    ? report.getContact()
                    : null;
            result.add(new LostPetReportResponse(
                    report.getId(),
                    report.getReportType(),
                    effectiveStatus,
                    report.getPetName(),
                    report.getDescription(),
                    report.getApproximateArea(),
                    report.getApproxLat(),
                    report.getApproxLon(),
                    report.getEventAt(),
                    visibleContact,
                    report.getCityId(),
                    cityNames.getOrDefault(report.getCityId(), "Город не указан"),
                    dogPreview,
                    reportPhotosById.get(report.getId()),
                    authorSummaries.get(report.getAuthorId()),
                    report.getCreatedAt(),
                    report.getUpdatedAt(),
                    report.getPublishedAt(),
                    report.getExpiresAt(),
                    report.getClosedAt(),
                    report.getExtendedAt(),
                    report.getModeratedAt(),
                    report.getRejectionReason(),
                    report.getRejectionComment(),
                    report.isAutoPublished()
            ));
        }
        return result;
    }

    private Map<UUID, String> cityNames(Collection<UUID> cityIds) {
        Map<UUID, String> result = new HashMap<>();
        for (City city : cities.findAllById(cityIds)) {
            result.put(city.getId(), city.getName());
        }
        return result;
    }

    private static LostPetReportType parseType(String raw) {
        if (raw == null) {
            throw new LostPetReportValidationException();
        }
        try {
            return LostPetReportType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new LostPetReportValidationException();
        }
    }

    private static LostPetReportType parseTypeFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LostPetReportType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidLostPetFilterException();
        }
    }

    private static String parseSearchPattern(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String query = raw.trim();
        if (query.length() < 2 || query.length() > 80) {
            throw new InvalidLostPetFilterException();
        }
        return "%" + escapeLike(query.toLowerCase(Locale.ROOT)) + "%";
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidLostPetFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidLostPetFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidLostPetFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidLostPetFilterException();
        }
    }

    private static String requiredText(String raw, int min, int max) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() < min || value.length() > max) {
            throw new LostPetReportValidationException();
        }
        return value;
    }

    private static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        return value.isEmpty() ? null : value;
    }

    private static String requiredContact(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() < 2 || value.length() > 160) {
            throw new LostPetReportValidationException();
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                throw new LostPetReportValidationException();
            }
        }
        return value;
    }

    /** Rounds to two decimal places (roughly a 1 km grid); never stores exact coordinates. */
    private static double roundCoarse(double value) {
        double rounded = Math.round(value * 100.0) / 100.0;
        return rounded == 0.0 ? 0.0 : rounded;
    }
}
