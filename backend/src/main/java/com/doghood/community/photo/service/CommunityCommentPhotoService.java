package com.doghood.community.photo.service;

import com.doghood.attachments.api.exception.EmptyFileException;
import com.doghood.attachments.api.exception.FileTooLargeException;
import com.doghood.attachments.api.exception.InvalidAttachmentException;
import com.doghood.attachments.api.exception.UnsupportedFileTypeException;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.attachments.storage.StorageProperties;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.exception.CommunityCommentNotFoundException;
import com.doghood.community.domain.CommunityComment;
import com.doghood.community.domain.CommunityCommentStatus;
import com.doghood.community.photo.api.dto.CommunityCommentPhotoResponse;
import com.doghood.community.photo.api.exception.CommunityCommentPhotoLimitException;
import com.doghood.community.photo.api.exception.CommunityCommentPhotoNotAllowedException;
import com.doghood.community.photo.api.exception.CommunityCommentPhotoNotFoundException;
import com.doghood.community.photo.domain.CommunityCommentPhoto;
import com.doghood.community.photo.repo.CommunityCommentPhotoRepository;
import com.doghood.community.repo.CommunityCommentRepository;
import com.doghood.community.service.CommunityCommentDeletingEvent;
import com.doghood.filesecurity.antivirus.AntivirusScanner;
import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;
import com.doghood.filesecurity.api.exception.FileInfectedException;
import com.doghood.filesecurity.config.FileSecurityProperties;
import com.doghood.filesecurity.service.FileMetadataSanitizer;
import com.doghood.filesecurity.service.QuarantineService;
import com.doghood.identity.service.PublisherTrustService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.context.event.EventListener;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Photos on community comments use the shared fail-closed antivirus scan,
 * lossless EXIF/GPS/comment stripping and private storage pipeline. Appends
 * are allowed while a comment awaits moderation, or on an auto-published
 * trusted comment while its author is still trusted; regular authors cannot
 * add unreviewed photos after a moderator decision.
 */
@Service
public class CommunityCommentPhotoService {

    public static final int MAX_PHOTOS_PER_COMMENT = 2;

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final CommunityCommentPhotoRepository photos;
    private final CommunityCommentRepository comments;
    private final PublisherTrustService trust;
    private final S3StorageService storage;
    private final AntivirusScanner antivirusScanner;
    private final FileMetadataSanitizer metadataSanitizer;
    private final QuarantineService quarantine;
    private final FileSecurityProperties fileSecurity;
    private final RateLimitService rateLimits;
    private final long maxFileSizeBytes;

    public CommunityCommentPhotoService(
            CommunityCommentPhotoRepository photos,
            CommunityCommentRepository comments,
            PublisherTrustService trust,
            S3StorageService storage,
            StorageProperties storageProperties,
            AntivirusScanner antivirusScanner,
            FileMetadataSanitizer metadataSanitizer,
            QuarantineService quarantine,
            FileSecurityProperties fileSecurity,
            RateLimitService rateLimits
    ) {
        this.photos = photos;
        this.comments = comments;
        this.trust = trust;
        this.storage = storage;
        this.antivirusScanner = antivirusScanner;
        this.metadataSanitizer = metadataSanitizer;
        this.quarantine = quarantine;
        this.fileSecurity = fileSecurity;
        this.rateLimits = rateLimits;
        this.maxFileSizeBytes = storageProperties.maxFileSize().toBytes();
    }

    @Transactional
    public CommunityCommentPhotoResponse upload(
            AuthenticatedUser author,
            UUID commentId,
            MultipartFile file
    ) {
        rateLimits.enforce(RateLimitRule.UPLOAD_USER, "user", author.userId().toString());

        // Quarantine inserts run in REQUIRES_NEW and need the comment row unlocked.
        CommunityComment preflight = requireOwnedComment(commentId, author, false);
        requireCanAttach(author, preflight);
        requireCapacity(commentId);

        InspectedImage image = inspect(author.userId(), commentId, file);

        CommunityComment locked = requireOwnedComment(commentId, author, true);
        requireCanAttach(author, locked);
        requireCapacity(commentId);

        String storageKey = UUID.randomUUID() + "." + image.extension();
        storage.put(storageKey, image.bytes(), image.mimeType());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        CommunityCommentPhoto photo = new CommunityCommentPhoto(
                UUID.randomUUID(),
                commentId,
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
    public void delete(AuthenticatedUser author, UUID commentId, UUID photoId) {
        requireOwnedComment(commentId, author, true);
        CommunityCommentPhoto photo = photos.findByIdAndCommentId(photoId, commentId)
                .orElseThrow(CommunityCommentPhotoNotFoundException::new);
        photos.delete(photo);
        photos.flush();
        deleteAfterCommit(photo.getStorageKey());
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<CommunityCommentPhotoResponse>> findPhotosForComments(
            Collection<UUID> commentIds
    ) {
        if (commentIds == null || commentIds.isEmpty()) {
            return Map.of();
        }
        return photos.findAllByCommentIds(commentIds.stream().distinct().toList()).stream()
                .collect(Collectors.groupingBy(
                        CommunityCommentPhoto::getCommentId,
                        LinkedHashMap::new,
                        Collectors.mapping(this::toResponse, Collectors.toList())
                ));
    }

    @EventListener
    public void onCommentDeleting(CommunityCommentDeletingEvent event) {
        for (CommunityCommentPhoto photo : photos.findAllByCommentId(event.commentId())) {
            deleteAfterCommit(photo.getStorageKey());
        }
    }

    private CommunityComment requireOwnedComment(
            UUID commentId,
            AuthenticatedUser author,
            boolean forUpdate
    ) {
        CommunityComment comment = forUpdate
                ? comments.findForUpdate(commentId).orElseThrow(CommunityCommentNotFoundException::new)
                : comments.findById(commentId).orElseThrow(CommunityCommentNotFoundException::new);
        if (!comment.getAuthorId().equals(author.userId())) {
            throw new CommunityCommentNotFoundException();
        }
        return comment;
    }

    private void requireCanAttach(AuthenticatedUser author, CommunityComment comment) {
        boolean pending = comment.getStatus() == CommunityCommentStatus.NEEDS_REVIEW;
        boolean trustedAutoPublished = comment.getStatus() == CommunityCommentStatus.PUBLISHED
                && comment.isAutoPublished()
                && trust.isTrusted(author.userId());
        if (!pending && !trustedAutoPublished) {
            throw new CommunityCommentPhotoNotAllowedException();
        }
    }

    private void requireCapacity(UUID commentId) {
        if (photos.countByCommentId(commentId) >= MAX_PHOTOS_PER_COMMENT) {
            throw new CommunityCommentPhotoLimitException();
        }
    }

    private InspectedImage inspect(UUID ownerId, UUID commentId, MultipartFile file) {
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
                    quarantine.quarantineForCommunityComment(
                            ownerId,
                            commentId,
                            bytes,
                            detected.mimeType(),
                            detected.extension(),
                            scanResult.signature()
                    );
                } catch (RuntimeException exception) {
                    System.getLogger(CommunityCommentPhotoService.class.getName())
                            .log(System.Logger.Level.WARNING,
                                    "Failed to store a rejected comment photo upload in quarantine");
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

    private CommunityCommentPhotoResponse toResponse(CommunityCommentPhoto photo) {
        S3StorageService.PresignedDownload download = storage.presignGet(photo.getStorageKey());
        return new CommunityCommentPhotoResponse(
                photo.getId(),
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

    private record InspectedImage(
            byte[] bytes,
            String mimeType,
            String extension,
            boolean metadataStripped
    ) {
    }
}
