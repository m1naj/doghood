package com.doghood.placephotos.service;

import com.doghood.attachments.api.exception.EmptyFileException;
import com.doghood.attachments.api.exception.FileTooLargeException;
import com.doghood.attachments.api.exception.InvalidAttachmentException;
import com.doghood.attachments.api.exception.UnsupportedFileTypeException;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.attachments.storage.StorageProperties;
import com.doghood.common.moderation.AppealTargetInfo;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.filesecurity.antivirus.AntivirusScanner;
import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;
import com.doghood.filesecurity.api.exception.FileInfectedException;
import com.doghood.filesecurity.config.FileSecurityProperties;
import com.doghood.filesecurity.service.FileMetadataSanitizer;
import com.doghood.filesecurity.service.QuarantineService;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.service.NotificationService;
import com.doghood.placephotos.api.dto.PlacePhotoPageResponse;
import com.doghood.placephotos.api.dto.PlacePhotoResponse;
import com.doghood.placephotos.api.exception.InvalidPlacePhotoFilterException;
import com.doghood.placephotos.api.exception.PlacePhotoConflictException;
import com.doghood.placephotos.api.exception.PlacePhotoLimitException;
import com.doghood.placephotos.api.exception.PlacePhotoNotAllowedException;
import com.doghood.placephotos.api.exception.PlacePhotoNotFoundException;
import com.doghood.placephotos.api.exception.PlacePhotoValidationException;
import com.doghood.placephotos.domain.PlacePhoto;
import com.doghood.placephotos.domain.PlacePhotoStatus;
import com.doghood.placephotos.repo.PlacePhotoRepository;
import com.doghood.places.service.PlaceReviewTarget;
import com.doghood.places.service.PlaceService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Place-card photos: JPEG/PNG/WebP up to 10 MB, scanned fail-closed, stripped
 * of EXIF/GPS/comments and stored privately. Every upload starts NEEDS_REVIEW;
 * only published photos are public, and the author can delete a photo in any
 * status (its private object is removed after commit).
 */
@Service
public class PlacePhotoService {

    public static final int MAX_PHOTOS_PER_PLACE = 6;
    public static final int DEFAULT_LIMIT = 12;
    public static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final List<PlacePhotoStatus> ACTIVE_STATUSES =
            List.of(PlacePhotoStatus.NEEDS_REVIEW, PlacePhotoStatus.PUBLISHED);

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final PlacePhotoRepository photos;
    private final PlaceService places;
    private final S3StorageService storage;
    private final AntivirusScanner antivirusScanner;
    private final FileMetadataSanitizer metadataSanitizer;
    private final QuarantineService quarantine;
    private final FileSecurityProperties fileSecurity;
    private final RateLimitService rateLimits;
    private final NotificationService notifications;
    private final long maxFileSizeBytes;

    public PlacePhotoService(
            PlacePhotoRepository photos,
            PlaceService places,
            S3StorageService storage,
            StorageProperties storageProperties,
            AntivirusScanner antivirusScanner,
            FileMetadataSanitizer metadataSanitizer,
            QuarantineService quarantine,
            FileSecurityProperties fileSecurity,
            RateLimitService rateLimits,
            NotificationService notifications
    ) {
        this.photos = photos;
        this.places = places;
        this.storage = storage;
        this.antivirusScanner = antivirusScanner;
        this.metadataSanitizer = metadataSanitizer;
        this.quarantine = quarantine;
        this.fileSecurity = fileSecurity;
        this.rateLimits = rateLimits;
        this.notifications = notifications;
        this.maxFileSizeBytes = storageProperties.maxFileSize().toBytes();
    }

    @Transactional
    public PlacePhotoResponse upload(AuthenticatedUser author, UUID placeId, MultipartFile file) {
        rateLimits.enforce(RateLimitRule.UPLOAD_USER, "user", author.userId().toString());
        PlaceReviewTarget target = places.getReviewTarget(placeId);
        if (target.demo()) {
            throw new PlacePhotoNotAllowedException();
        }
        requireCapacity(placeId);

        InspectedImage image = inspect(author.userId(), placeId, file);
        requireCapacity(placeId);

        String storageKey = UUID.randomUUID() + "." + image.extension();
        storage.put(storageKey, image.bytes(), image.mimeType());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        PlacePhoto photo = new PlacePhoto(
                UUID.randomUUID(),
                placeId,
                author.userId(),
                storageKey,
                image.mimeType(),
                image.bytes().length,
                now,
                now,
                image.metadataStripped()
        );
        try {
            photos.saveAndFlush(photo);
        } catch (RuntimeException exception) {
            storage.deleteQuietly(storageKey);
            throw exception;
        }
        deleteOnRollback(storageKey);
        return toResponse(photo);
    }

    @Transactional
    public void delete(AuthenticatedUser author, UUID placeId, UUID photoId) {
        PlaceReviewTarget target = places.getReviewTarget(placeId);
        if (target == null) {
            throw new PlacePhotoNotFoundException();
        }
        PlacePhoto photo = photos.findById(photoId)
                .filter(candidate -> candidate.getPlaceId().equals(placeId))
                .filter(candidate -> candidate.getAuthorId().equals(author.userId()))
                .orElseThrow(PlacePhotoNotFoundException::new);
        photos.delete(photo);
        photos.flush();
        deleteAfterCommit(photo.getStorageKey());
    }

    @Transactional(readOnly = true)
    public PlacePhotoPageResponse listPublished(UUID placeId, String limitRaw, String offsetRaw) {
        places.getReviewTarget(placeId);
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);
        long total = photos.countByPlaceIdAndModerationStatus(placeId, PlacePhotoStatus.PUBLISHED);
        if (total == 0) {
            return new PlacePhotoPageResponse(List.of(), 0, limit, offset);
        }
        List<PlacePhoto> window = photos.findPublished(
                placeId, PlacePhotoStatus.PUBLISHED, PageRequest.of(0, offset + limit));
        List<PlacePhotoResponse> items = window.stream()
                .skip(offset)
                .limit(limit)
                .map(this::toResponse)
                .toList();
        return new PlacePhotoPageResponse(items, total, limit, offset);
    }

    @Transactional(readOnly = true)
    public List<PlacePhotoResponse> listMine(UUID authorId, UUID placeId) {
        places.getReviewTarget(placeId);
        return photos.findAllByPlaceIdAndAuthorIdOrderByCreatedAtDescIdDesc(placeId, authorId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, PlacePhotoModerationItem> getModerationItems(Collection<UUID> photoIds) {
        if (photoIds == null || photoIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, PlacePhotoModerationItem> result = new HashMap<>();
        for (PlacePhoto photo : photos.findAllById(photoIds)) {
            result.put(photo.getId(), new PlacePhotoModerationItem(
                    photo.getId(),
                    photo.getPlaceId(),
                    photo.getCreatedAt(),
                    toResponse(photo)
            ));
        }
        return result;
    }

    @Transactional
    public Instant publish(UUID photoId, UUID moderatorId) {
        PlacePhoto photo = requirePending(photoId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        photo.publish(moderatorId, at);
        photos.saveAndFlush(photo);
        notifications.notifyModerationApproved(
                photo.getAuthorId(),
                ModerationTargetType.PLACE_PHOTO,
                photo.getId(),
                "/places/" + photo.getPlaceId()
        );
        return at;
    }

    @Transactional
    public Instant reject(
            UUID photoId,
            UUID moderatorId,
            ModerationRejectionReason reason,
            String comment
    ) {
        if (reason == null) {
            throw new PlacePhotoValidationException();
        }
        PlacePhoto photo = requirePending(photoId);
        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        photo.reject(moderatorId, at, reason, comment);
        photos.saveAndFlush(photo);
        notifications.notifyModerationRejected(
                photo.getAuthorId(),
                ModerationTargetType.PLACE_PHOTO,
                photo.getId(),
                reason,
                comment,
                "/places/" + photo.getPlaceId()
        );
        return at;
    }

    @Transactional
    public void overturnRejection(UUID photoId, UUID adminId, Instant at) {
        if (adminId == null || at == null) {
            throw new IllegalArgumentException("Admin and decision time are required");
        }
        PlacePhoto photo = photos.findForUpdate(photoId)
                .orElseThrow(PlacePhotoNotFoundException::new);
        if (photo.getModerationStatus() != PlacePhotoStatus.REJECTED) {
            throw new PlacePhotoConflictException();
        }
        photo.publishOnAppeal(adminId, at);
        photos.saveAndFlush(photo);
    }

    @Transactional(readOnly = true)
    public Optional<AppealTargetInfo> getAppealTarget(UUID photoId) {
        return photos.findById(photoId)
                .map(photo -> new AppealTargetInfo(
                        photo.getId(),
                        photo.getAuthorId(),
                        photo.getModerationStatus() == PlacePhotoStatus.REJECTED,
                        photo.getModeratedAt()
                ));
    }

    @Transactional(readOnly = true)
    public Optional<UUID> findPlaceId(UUID photoId) {
        return photos.findById(photoId).map(PlacePhoto::getPlaceId);
    }

    private PlacePhoto requirePending(UUID photoId) {
        PlacePhoto photo = photos.findForUpdate(photoId)
                .orElseThrow(PlacePhotoNotFoundException::new);
        if (photo.getModerationStatus() != PlacePhotoStatus.NEEDS_REVIEW) {
            throw new PlacePhotoConflictException();
        }
        return photo;
    }

    private void requireCapacity(UUID placeId) {
        if (photos.countActive(placeId, ACTIVE_STATUSES) >= MAX_PHOTOS_PER_PLACE) {
            throw new PlacePhotoLimitException();
        }
    }

    private InspectedImage inspect(UUID ownerId, UUID placeId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new EmptyFileException();
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new FileTooLargeException();
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new InvalidAttachmentException();
        }
        if (bytes.length == 0) {
            throw new EmptyFileException();
        }
        if (bytes.length > maxFileSizeBytes) {
            throw new FileTooLargeException();
        }

        DetectedFile detected = detectImage(bytes);
        AntivirusScanner.ScanResult scanResult = antivirusScanner.scan(bytes);
        if (scanResult == null) {
            throw new AntivirusUnavailableException();
        }
        if (scanResult.verdict() == AntivirusScanner.Verdict.INFECTED) {
            if (fileSecurity.quarantineEnabled()) {
                try {
                    quarantine.quarantineForPlacePhoto(
                            ownerId,
                            placeId,
                            bytes,
                            detected.mimeType(),
                            detected.extension(),
                            scanResult.signature()
                    );
                } catch (RuntimeException exception) {
                    System.getLogger(PlacePhotoService.class.getName())
                            .log(System.Logger.Level.WARNING,
                                    "Failed to store a rejected place photo upload in quarantine");
                }
            }
            throw new FileInfectedException();
        }

        FileMetadataSanitizer.SanitizedContent sanitized =
                metadataSanitizer.sanitize(detected.mimeType(), bytes);
        return new InspectedImage(
                sanitized.bytes(),
                detected.mimeType(),
                detected.extension(),
                sanitized.metadataStripped()
        );
    }

    private PlacePhotoResponse toResponse(PlacePhoto photo) {
        S3StorageService.PresignedDownload download = storage.presignGet(photo.getStorageKey());
        return new PlacePhotoResponse(
                photo.getId(),
                photo.getPlaceId(),
                photo.getMimeType(),
                photo.getSizeBytes(),
                download.url(),
                download.expiresAt(),
                photo.getModerationStatus(),
                photo.getCreatedAt(),
                photo.getUpdatedAt(),
                photo.getPublishedAt(),
                photo.getModeratedAt(),
                photo.getRejectionReason(),
                photo.getRejectionComment()
        );
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidPlacePhotoFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidPlacePhotoFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidPlacePhotoFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidPlacePhotoFilterException();
        }
    }

    private void deleteAfterCommit(String storageKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    storage.deleteQuietly(storageKey);
                }
            });
        } else {
            storage.deleteQuietly(storageKey);
        }
    }

    private void deleteOnRollback(String storageKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storage.deleteQuietly(storageKey);
                    }
                }
            });
        }
    }

    private static DetectedFile detectImage(byte[] bytes) {
        if (startsWith(bytes, JPEG_SIGNATURE)) {
            return new DetectedFile("image/jpeg", "jpg");
        }
        if (startsWith(bytes, PNG_SIGNATURE)) {
            return new DetectedFile("image/png", "png");
        }
        if (bytes.length >= 12
                && asciiAt(bytes, 0, "RIFF")
                && asciiAt(bytes, 8, "WEBP")) {
            return new DetectedFile("image/webp", "webp");
        }
        throw new UnsupportedFileTypeException();
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if (bytes[index] != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private static boolean asciiAt(byte[] bytes, int offset, String expected) {
        byte[] expectedBytes = expected.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < offset + expectedBytes.length) {
            return false;
        }
        for (int index = 0; index < expectedBytes.length; index++) {
            if (bytes[offset + index] != expectedBytes[index]) {
                return false;
            }
        }
        return true;
    }

    private record DetectedFile(String mimeType, String extension) {
    }

    private record InspectedImage(
            byte[] bytes,
            String mimeType,
            String extension,
            boolean metadataStripped
    ) {
    }
}
