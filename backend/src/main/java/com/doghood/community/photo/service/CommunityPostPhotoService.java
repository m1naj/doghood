package com.doghood.community.photo.service;

import com.doghood.attachments.api.exception.EmptyFileException;
import com.doghood.attachments.api.exception.FileTooLargeException;
import com.doghood.attachments.api.exception.InvalidAttachmentException;
import com.doghood.attachments.api.exception.UnsupportedFileTypeException;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.attachments.storage.StorageProperties;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.exception.CommunityPostNotFoundException;
import com.doghood.community.domain.CommunityPost;
import com.doghood.community.domain.CommunityPostStatus;
import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;
import com.doghood.community.photo.api.exception.CommunityPostPhotoLimitException;
import com.doghood.community.photo.api.exception.CommunityPostPhotoNotAllowedException;
import com.doghood.community.photo.api.exception.CommunityPostPhotoNotFoundException;
import com.doghood.community.photo.domain.CommunityPostPhoto;
import com.doghood.community.photo.repo.CommunityPostPhotoRepository;
import com.doghood.community.repo.CommunityPostRepository;
import com.doghood.community.service.CommunityPostDeletingEvent;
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
 * Community post photos use the same fail-closed antivirus scan, private
 * storage and lossless EXIF/GPS/comment stripping as dog and lost-pet photos.
 * Appends are allowed while a post is awaiting moderation, and on an
 * auto-published post while its author is still a trusted publisher; this
 * prevents adding unreviewed photos to an already moderated post later.
 */
@Service
public class CommunityPostPhotoService {

    public static final int MAX_PHOTOS_PER_POST = 4;

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final CommunityPostPhotoRepository photos;
    private final CommunityPostRepository posts;
    private final PublisherTrustService trust;
    private final S3StorageService storage;
    private final AntivirusScanner antivirusScanner;
    private final FileMetadataSanitizer metadataSanitizer;
    private final QuarantineService quarantine;
    private final FileSecurityProperties fileSecurity;
    private final RateLimitService rateLimits;
    private final long maxFileSizeBytes;

    public CommunityPostPhotoService(
            CommunityPostPhotoRepository photos,
            CommunityPostRepository posts,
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
        this.posts = posts;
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
    public CommunityPostPhotoResponse upload(
            AuthenticatedUser author,
            UUID postId,
            MultipartFile file
    ) {
        rateLimits.enforce(RateLimitRule.UPLOAD_USER, "user", author.userId().toString());

        // Preflight without holding a row lock: quarantine inserts run in a
        // separate transaction and need the post row to stay unlocked.
        CommunityPost preflight = requireOwnedPost(postId, author, false);
        requireCanAttach(author, preflight);
        requireCapacity(postId);

        InspectedImage image = inspect(author.userId(), postId, file);

        // Re-check authorization and capacity under the post row lock so
        // concurrent uploads cannot exceed the per-post limit or race moderation.
        CommunityPost locked = requireOwnedPost(postId, author, true);
        requireCanAttach(author, locked);
        requireCapacity(postId);

        String storageKey = UUID.randomUUID() + "." + image.extension();
        storage.put(storageKey, image.bytes(), image.mimeType());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        CommunityPostPhoto photo = new CommunityPostPhoto(
                UUID.randomUUID(),
                postId,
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

    /**
     * Author-only photo removal works in any post status (it only reduces
     * content); missing posts and someone else's post/photo are both 404.
     */
    @Transactional
    public void delete(AuthenticatedUser author, UUID postId, UUID photoId) {
        requireOwnedPost(postId, author, true);
        CommunityPostPhoto photo = photos.findByIdAndPostId(photoId, postId)
                .orElseThrow(CommunityPostPhotoNotFoundException::new);
        photos.delete(photo);
        photos.flush();
        deleteAfterCommit(photo.getStorageKey());
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<CommunityPostPhotoResponse>> findPhotosForPosts(
            Collection<UUID> postIds
    ) {
        if (postIds == null || postIds.isEmpty()) {
            return Map.of();
        }
        return photos.findAllByPostIds(postIds.stream().distinct().toList()).stream()
                .collect(Collectors.groupingBy(
                        CommunityPostPhoto::getPostId,
                        LinkedHashMap::new,
                        Collectors.mapping(this::toResponse, Collectors.toList())
                ));
    }

    @EventListener
    public void onPostDeleting(CommunityPostDeletingEvent event) {
        for (CommunityPostPhoto photo : photos.findAllByPostId(event.postId())) {
            deleteAfterCommit(photo.getStorageKey());
        }
    }

    private CommunityPost requireOwnedPost(UUID postId, AuthenticatedUser author, boolean forUpdate) {
        CommunityPost post = forUpdate
                ? posts.findForUpdate(postId).orElseThrow(CommunityPostNotFoundException::new)
                : posts.findById(postId).orElseThrow(CommunityPostNotFoundException::new);
        if (!post.getAuthorId().equals(author.userId())) {
            throw new CommunityPostNotFoundException();
        }
        return post;
    }

    private void requireCanAttach(AuthenticatedUser author, CommunityPost post) {
        boolean pending = post.getStatus() == CommunityPostStatus.NEEDS_REVIEW;
        boolean trustedAutoPublished = post.getStatus() == CommunityPostStatus.PUBLISHED
                && post.isAutoPublished()
                && trust.isTrusted(author.userId());
        if (!pending && !trustedAutoPublished) {
            throw new CommunityPostPhotoNotAllowedException();
        }
    }

    private void requireCapacity(UUID postId) {
        if (photos.countByPostId(postId) >= MAX_PHOTOS_PER_POST) {
            throw new CommunityPostPhotoLimitException();
        }
    }

    private InspectedImage inspect(UUID ownerId, UUID postId, MultipartFile file) {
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
                    quarantine.quarantineForCommunityPost(
                            ownerId,
                            postId,
                            bytes,
                            detected.mimeType(),
                            detected.extension(),
                            scanResult.signature()
                    );
                } catch (RuntimeException exception) {
                    // Never accept an infected file; quarantine failure only affects admin visibility.
                    // Do not log file contents, names, signatures or owner data.
                    System.getLogger(CommunityPostPhotoService.class.getName())
                            .log(System.Logger.Level.WARNING,
                                    "Failed to store a rejected community photo upload in quarantine");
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

    private CommunityPostPhotoResponse toResponse(CommunityPostPhoto photo) {
        S3StorageService.PresignedDownload download = storage.presignGet(photo.getStorageKey());
        return new CommunityPostPhotoResponse(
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
