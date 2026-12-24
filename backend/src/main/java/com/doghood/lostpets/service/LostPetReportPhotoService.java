package com.doghood.lostpets.service;

import com.doghood.attachments.api.exception.EmptyFileException;
import com.doghood.attachments.api.exception.FileTooLargeException;
import com.doghood.attachments.api.exception.InvalidAttachmentException;
import com.doghood.attachments.api.exception.UnsupportedFileTypeException;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.attachments.storage.StorageProperties;
import com.doghood.filesecurity.antivirus.AntivirusScanner;
import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;
import com.doghood.filesecurity.api.exception.FileInfectedException;
import com.doghood.filesecurity.config.FileSecurityProperties;
import com.doghood.filesecurity.service.FileMetadataSanitizer;
import com.doghood.filesecurity.service.QuarantineService;
import com.doghood.lostpets.domain.LostPetReportPhoto;
import com.doghood.lostpets.repo.LostPetReportPhotoRepository;
import com.doghood.pets.api.dto.DogPhotoResponse;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Private photo storage for FOUND reports and LOST reports without a linked
 * dog profile. Files pass the same fail-closed antivirus scan and lossless
 * EXIF/GPS/comment stripping as dog photos; originals/filenames never leave
 * the upload request and storage keys never appear in API responses/logs.
 */
@Service
public class LostPetReportPhotoService {

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final LostPetReportPhotoRepository photos;
    private final S3StorageService storage;
    private final AntivirusScanner antivirusScanner;
    private final FileMetadataSanitizer metadataSanitizer;
    private final QuarantineService quarantine;
    private final FileSecurityProperties fileSecurity;
    private final RateLimitService rateLimits;
    private final long maxFileSizeBytes;

    public LostPetReportPhotoService(
            LostPetReportPhotoRepository photos,
            S3StorageService storage,
            StorageProperties storageProperties,
            AntivirusScanner antivirusScanner,
            FileMetadataSanitizer metadataSanitizer,
            QuarantineService quarantine,
            FileSecurityProperties fileSecurity,
            RateLimitService rateLimits
    ) {
        this.photos = photos;
        this.storage = storage;
        this.antivirusScanner = antivirusScanner;
        this.metadataSanitizer = metadataSanitizer;
        this.quarantine = quarantine;
        this.fileSecurity = fileSecurity;
        this.rateLimits = rateLimits;
        this.maxFileSizeBytes = storageProperties.maxFileSize().toBytes();
    }

    @Transactional(readOnly = true)
    public DogPhotoResponse findPhoto(UUID reportId) {
        return photos.findById(reportId).map(this::toResponse).orElse(null);
    }

    @Transactional(readOnly = true)
    public Map<UUID, DogPhotoResponse> findPhotos(Collection<UUID> reportIds) {
        if (reportIds == null || reportIds.isEmpty()) {
            return Map.of();
        }
        return photos.findAllByReportIdIn(reportIds).stream()
                .collect(Collectors.toMap(LostPetReportPhoto::getReportId, this::toResponse));
    }

    /**
     * Validates, scans, sanitizes and stores a report photo, replacing an
     * existing pending-report photo when present. Caller owns the transaction
     * and has already checked author/ownership/status preconditions.
     */
    @Transactional
    public void storePhoto(UUID ownerId, UUID reportId, MultipartFile file) {
        rateLimits.enforce(RateLimitRule.UPLOAD_USER, "user", ownerId.toString());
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
                    quarantine.quarantineForLostPetReport(
                            ownerId,
                            reportId,
                            bytes,
                            detected.mimeType(),
                            detected.extension(),
                            scanResult.signature()
                    );
                } catch (RuntimeException exception) {
                    // Never accept an infected file; quarantine failure only affects admin visibility.
                    System.getLogger(LostPetReportPhotoService.class.getName())
                            .log(System.Logger.Level.WARNING, "Failed to store a rejected report upload in quarantine");
                }
            }
            throw new FileInfectedException();
        }

        FileMetadataSanitizer.SanitizedContent sanitized =
                metadataSanitizer.sanitize(detected.mimeType(), bytes);
        byte[] sanitizedBytes = sanitized.bytes();
        String newKey = UUID.randomUUID() + "." + detected.extension();
        storage.put(newKey, sanitizedBytes, detected.mimeType());

        Instant now = Instant.now();
        LostPetReportPhoto existing = photos.findById(reportId).orElse(null);
        String oldKey = existing == null ? null : existing.getStorageKey();
        try {
            if (existing == null) {
                photos.saveAndFlush(new LostPetReportPhoto(
                        reportId,
                        ownerId,
                        newKey,
                        detected.mimeType(),
                        sanitizedBytes.length,
                        now,
                        now,
                        sanitized.metadataStripped()
                ));
            } else {
                existing.replace(
                        newKey,
                        detected.mimeType(),
                        sanitizedBytes.length,
                        now,
                        now,
                        sanitized.metadataStripped()
                );
                photos.saveAndFlush(existing);
            }
        } catch (RuntimeException exception) {
            storage.deleteQuietly(newKey);
            throw exception;
        }
        deleteOnRollback(newKey);
        if (oldKey != null) {
            deleteAfterCommit(oldKey);
        }
    }

    @Transactional
    public void deletePhoto(UUID reportId) {
        LostPetReportPhoto existing = photos.findById(reportId).orElse(null);
        if (existing == null) {
            return;
        }
        photos.delete(existing);
        photos.flush();
        deleteAfterCommit(existing.getStorageKey());
    }

    private DogPhotoResponse toResponse(LostPetReportPhoto photo) {
        S3StorageService.PresignedDownload download = storage.presignGet(photo.getStorageKey());
        return new DogPhotoResponse(
                photo.getReportId(),
                photo.getMimeType(),
                photo.getSizeBytes(),
                photo.getCreatedAt(),
                download.url(),
                download.expiresAt()
        );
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
}
