package com.doghood.owner.service;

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
import com.doghood.owner.api.dto.ProfileAvatarResponse;
import com.doghood.owner.domain.ProfileAvatar;
import com.doghood.owner.repo.ProfileAvatarRepository;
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
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Private profile avatar storage using the shared fail-closed antivirus scan,
 * lossless EXIF/GPS/comment stripping and quarantine pipeline. Original
 * filenames/client MIME types are never stored; responses only carry short-lived
 * signed URLs.
 */
@Service
public class ProfileAvatarService {

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final ProfileAvatarRepository avatars;
    private final S3StorageService storage;
    private final AntivirusScanner antivirusScanner;
    private final FileMetadataSanitizer metadataSanitizer;
    private final QuarantineService quarantine;
    private final FileSecurityProperties fileSecurity;
    private final RateLimitService rateLimits;
    private final long maxFileSizeBytes;

    public ProfileAvatarService(
            ProfileAvatarRepository avatars,
            S3StorageService storage,
            StorageProperties storageProperties,
            AntivirusScanner antivirusScanner,
            FileMetadataSanitizer metadataSanitizer,
            QuarantineService quarantine,
            FileSecurityProperties fileSecurity,
            RateLimitService rateLimits
    ) {
        this.avatars = avatars;
        this.storage = storage;
        this.antivirusScanner = antivirusScanner;
        this.metadataSanitizer = metadataSanitizer;
        this.quarantine = quarantine;
        this.fileSecurity = fileSecurity;
        this.rateLimits = rateLimits;
        this.maxFileSizeBytes = storageProperties.maxFileSize().toBytes();
    }

    @Transactional
    public ProfileAvatarResponse upload(UUID ownerId, MultipartFile file) {
        rateLimits.enforce(RateLimitRule.UPLOAD_USER, "user", ownerId.toString());
        InspectedImage image = inspect(ownerId, file);

        String newKey = UUID.randomUUID() + "." + image.extension();
        storage.put(newKey, image.bytes(), image.mimeType());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ProfileAvatar existing = avatars.findById(ownerId).orElse(null);
        String oldKey = existing == null ? null : existing.getStorageKey();
        try {
            if (existing == null) {
                avatars.saveAndFlush(new ProfileAvatar(
                        ownerId,
                        newKey,
                        image.mimeType(),
                        image.bytes().length,
                        now,
                        now,
                        image.metadataStripped()
                ));
            } else {
                existing.replace(
                        newKey,
                        image.mimeType(),
                        image.bytes().length,
                        now,
                        now,
                        image.metadataStripped()
                );
                avatars.saveAndFlush(existing);
            }
        } catch (RuntimeException exception) {
            storage.deleteQuietly(newKey);
            throw exception;
        }
        deleteOnRollback(newKey);
        if (oldKey != null) {
            deleteAfterCommit(oldKey);
        }
        return avatars.findById(ownerId)
                .map(this::toResponse)
                .orElseThrow();
    }

    @Transactional
    public void delete(UUID ownerId) {
        ProfileAvatar existing = avatars.findById(ownerId).orElse(null);
        if (existing == null) {
            return;
        }
        avatars.delete(existing);
        avatars.flush();
        deleteAfterCommit(existing.getStorageKey());
    }

    @Transactional(readOnly = true)
    public ProfileAvatarResponse findForUser(UUID userId) {
        return avatars.findById(userId).map(this::toResponse).orElse(null);
    }

    @Transactional(readOnly = true)
    public Map<UUID, ProfileAvatarResponse> findForUsers(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return avatars.findAllByUserIdIn(userIds.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(ProfileAvatar::getUserId, this::toResponse));
    }

    private InspectedImage inspect(UUID ownerId, MultipartFile file) {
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
                    quarantine.quarantineForAvatar(
                            ownerId,
                            ownerId,
                            bytes,
                            detected.mimeType(),
                            detected.extension(),
                            scanResult.signature()
                    );
                } catch (RuntimeException exception) {
                    System.getLogger(ProfileAvatarService.class.getName())
                            .log(System.Logger.Level.WARNING,
                                    "Failed to store a rejected avatar upload in quarantine");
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

    private ProfileAvatarResponse toResponse(ProfileAvatar avatar) {
        S3StorageService.PresignedDownload download = storage.presignGet(avatar.getStorageKey());
        return new ProfileAvatarResponse(
                avatar.getMimeType(),
                avatar.getSizeBytes(),
                avatar.getCreatedAt(),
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

    private record InspectedImage(
            byte[] bytes,
            String mimeType,
            String extension,
            boolean metadataStripped
    ) {
    }
}
