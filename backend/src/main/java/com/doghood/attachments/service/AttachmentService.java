package com.doghood.attachments.service;

import com.doghood.attachments.api.dto.AttachmentResponse;
import com.doghood.attachments.api.exception.AttachmentNotFoundException;
import com.doghood.attachments.api.exception.EmptyFileException;
import com.doghood.attachments.api.exception.FileTooLargeException;
import com.doghood.attachments.api.exception.InvalidAttachmentException;
import com.doghood.attachments.api.exception.UnsupportedFileTypeException;
import com.doghood.attachments.domain.Attachment;
import com.doghood.attachments.domain.AttachmentPurpose;
import com.doghood.attachments.repo.AttachmentRepository;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.attachments.storage.StorageProperties;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.filesecurity.antivirus.AntivirusScanner;
import com.doghood.filesecurity.api.exception.AntivirusUnavailableException;
import com.doghood.filesecurity.api.exception.FileInfectedException;
import com.doghood.filesecurity.config.FileSecurityProperties;
import com.doghood.filesecurity.service.FileMetadataSanitizer;
import com.doghood.filesecurity.service.QuarantineService;
import com.doghood.pets.api.dto.DogPhotoResponse;
import com.doghood.pets.service.DogAccessService;
import com.doghood.pets.service.DogAccessService.DogAccess;
import com.doghood.pets.service.DogDeletingEvent;
import com.doghood.pets.service.DogPhotoGateway;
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
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AttachmentService implements DogPhotoGateway {

    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private final AttachmentRepository attachments;
    private final DogAccessService dogs;
    private final S3StorageService storage;
    private final AntivirusScanner antivirusScanner;
    private final FileMetadataSanitizer metadataSanitizer;
    private final QuarantineService quarantine;
    private final FileSecurityProperties fileSecurity;
    private final RateLimitService rateLimits;
    private final long maxFileSizeBytes;

    public AttachmentService(
            AttachmentRepository attachments,
            DogAccessService dogs,
            S3StorageService storage,
            StorageProperties properties,
            AntivirusScanner antivirusScanner,
            FileMetadataSanitizer metadataSanitizer,
            QuarantineService quarantine,
            FileSecurityProperties fileSecurity,
            RateLimitService rateLimits
    ) {
        this.attachments = attachments;
        this.dogs = dogs;
        this.storage = storage;
        this.antivirusScanner = antivirusScanner;
        this.metadataSanitizer = metadataSanitizer;
        this.quarantine = quarantine;
        this.fileSecurity = fileSecurity;
        this.rateLimits = rateLimits;
        this.maxFileSizeBytes = properties.maxFileSize().toBytes();
    }

    /**
     * Internal attachment metadata passed between modules; storage keys never leave
     * the attachment/storage boundary through API DTOs.
     */
    public record AttachmentDetails(
            UUID id,
            UUID dogId,
            UUID ownerId,
            String storageKey,
            String mimeType,
            long sizeBytes,
            Instant createdAt,
            Instant antivirusCheckedAt,
            boolean metadataStripped
    ) {
    }

    private record DetectedFile(String mimeType, String extension) {
    }

    @Transactional
    public AttachmentResponse upload(AuthenticatedUser owner, UUID dogId, MultipartFile file) {
        return toResponse(store(owner, dogId, AttachmentPurpose.HEALTH_EVENT, file));
    }

    @Override
    @Transactional
    public DogPhotoResponse storeProfilePhoto(AuthenticatedUser owner, UUID dogId, MultipartFile file) {
        return toPhotoResponse(store(owner, dogId, AttachmentPurpose.PROFILE_PHOTO, file));
    }

    /**
     * Validates the file signature and size, stores the object privately, and only
     * then persists the attachment metadata. File names and client MIME types are
     * never trusted or stored.
     */
    private AttachmentDetails store(
            AuthenticatedUser owner,
            UUID dogId,
            AttachmentPurpose purpose,
            MultipartFile file
    ) {
        rateLimits.enforce(RateLimitRule.UPLOAD_USER, "user", owner.userId().toString());
        DogAccess dogAccess = dogs.requireWriteAccess(owner, dogId);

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

        DetectedFile detected = detect(bytes);
        if ((purpose == AttachmentPurpose.PROFILE_PHOTO || purpose == AttachmentPurpose.GALLERY)
                && !detected.mimeType().startsWith("image/")) {
            throw new UnsupportedFileTypeException();
        }

        AntivirusScanner.ScanResult scanResult = antivirusScanner.scan(bytes);
        if (scanResult == null) {
            throw new AntivirusUnavailableException();
        }
        if (scanResult.verdict() == AntivirusScanner.Verdict.INFECTED) {
            if (fileSecurity.quarantineEnabled()) {
                try {
                    quarantine.quarantine(
                            dogAccess.ownerId(),
                            dogId,
                            bytes,
                            detected.mimeType(),
                            detected.extension(),
                            scanResult.signature()
                    );
                } catch (RuntimeException exception) {
                    // Never accept an infected file; quarantine failure only affects admin visibility.
                    // Do not log file contents, filenames, signatures or owner data.
                    System.getLogger(AttachmentService.class.getName())
                            .log(System.Logger.Level.WARNING, "Failed to store a rejected upload in quarantine");
                }
            }
            throw new FileInfectedException();
        }

        FileMetadataSanitizer.SanitizedContent sanitized =
                metadataSanitizer.sanitize(detected.mimeType(), bytes);
        byte[] sanitizedBytes = sanitized.bytes();
        String storageKey = UUID.randomUUID() + "." + detected.extension();
        storage.put(storageKey, sanitizedBytes, detected.mimeType());

        Instant now = Instant.now();
        Attachment attachment = new Attachment(
                UUID.randomUUID(),
                dogId,
                dogAccess.ownerId(),
                storageKey,
                detected.mimeType(),
                sanitizedBytes.length,
                purpose,
                now,
                now,
                sanitized.metadataStripped()
        );

        try {
            attachments.saveAndFlush(attachment);
        } catch (RuntimeException exception) {
            storage.deleteQuietly(storageKey);
            throw exception;
        }

        return toDetails(attachment);
    }

    @Transactional(readOnly = true)
    public AttachmentDetails requireOwnedHealthAttachment(
            AuthenticatedUser caller,
            UUID dogId,
            UUID attachmentId
    ) {
        dogs.requireWriteAccess(caller, dogId);
        return attachments.findByIdAndDogIdAndPurpose(
                        attachmentId, dogId, AttachmentPurpose.HEALTH_EVENT)
                .map(this::toDetails)
                .orElseThrow(AttachmentNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Map<UUID, AttachmentDetails> findAccessibleHealthAttachments(
            AuthenticatedUser caller,
            UUID dogId,
            Collection<UUID> attachmentIds
    ) {
        dogs.requireReadAccess(caller, dogId);
        if (attachmentIds.isEmpty()) {
            return Map.of();
        }
        return attachments.findAllByIdInAndDogIdAndPurpose(
                        attachmentIds, dogId, AttachmentPurpose.HEALTH_EVENT
                ).stream()
                .collect(Collectors.toMap(Attachment::getId, this::toDetails));
    }

    /**
     * Stores a private gallery image through the same signature/antivirus/
     * metadata pipeline as health attachments and profile photos.
     */
    @Transactional
    public AttachmentDetails storeGalleryPhoto(
            AuthenticatedUser owner,
            UUID dogId,
            MultipartFile file
    ) {
        return store(owner, dogId, AttachmentPurpose.GALLERY, file);
    }

    @Transactional(readOnly = true)
    public Map<UUID, AttachmentDetails> findGalleryAttachments(
            UUID dogId,
            Collection<UUID> attachmentIds
    ) {
        if (attachmentIds.isEmpty()) {
            return Map.of();
        }
        return attachments.findAllByIdInAndDogIdAndPurpose(
                        attachmentIds, dogId, AttachmentPurpose.GALLERY
                ).stream()
                .collect(Collectors.toMap(Attachment::getId, this::toDetails));
    }

    @Transactional(readOnly = true)
    public AttachmentResponse getDownloadUrl(AuthenticatedUser caller, UUID attachmentId) {
        Attachment attachment = attachments.findById(attachmentId)
                .filter(item -> item.getPurpose() == AttachmentPurpose.HEALTH_EVENT)
                .orElseThrow(AttachmentNotFoundException::new);
        if (dogs.findAccess(caller.userId(), attachment.getDogId()).isEmpty()) {
            throw new AttachmentNotFoundException();
        }
        return toResponse(toDetails(attachment));
    }

    public AttachmentResponse toResponse(AttachmentDetails details) {
        S3StorageService.PresignedDownload download = storage.presignGet(details.storageKey());
        return new AttachmentResponse(
                details.id(),
                details.mimeType(),
                details.sizeBytes(),
                details.createdAt(),
                download.url(),
                download.expiresAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DogPhotoResponse findAccessiblePhoto(AuthenticatedUser caller, UUID photoAttachmentId) {
        Attachment attachment = attachments.findById(photoAttachmentId)
                .filter(item -> item.getPurpose() == AttachmentPurpose.PROFILE_PHOTO)
                .orElse(null);
        if (attachment == null || dogs.findAccess(caller.userId(), attachment.getDogId()).isEmpty()) {
            return null;
        }
        return toPhotoResponse(attachment);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, DogPhotoResponse> findAccessiblePhotos(
            AuthenticatedUser caller,
            Collection<UUID> photoAttachmentIds
    ) {
        if (photoAttachmentIds.isEmpty()) {
            return Map.of();
        }
        List<Attachment> photos = attachments.findAllByIdInAndPurpose(
                photoAttachmentIds, AttachmentPurpose.PROFILE_PHOTO);
        if (photos.isEmpty()) {
            return Map.of();
        }
        Set<UUID> accessibleDogs = dogs.accessibleDogIds(
                caller.userId(),
                photos.stream().map(Attachment::getDogId).collect(Collectors.toSet())
        );
        return photos.stream()
                .filter(photo -> accessibleDogs.contains(photo.getDogId()))
                .collect(Collectors.toMap(Attachment::getId, this::toPhotoResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public DogPhotoResponse findPublicDogPhoto(UUID dogId, UUID photoAttachmentId) {
        return attachments.findByIdAndDogIdAndPurpose(
                        photoAttachmentId, dogId, AttachmentPurpose.PROFILE_PHOTO
                )
                .map(this::toPhotoResponse)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public DogPhotoResponse findReportPhoto(UUID dogId, UUID photoAttachmentId) {
        return attachments.findByIdAndDogIdAndPurpose(
                        photoAttachmentId, dogId, AttachmentPurpose.PROFILE_PHOTO
                )
                .map(this::toPhotoResponse)
                .orElse(null);
    }

    @Override
    @Transactional
    public void release(UUID photoAttachmentId) {
        deleteUnlinked(photoAttachmentId);
    }

    @Transactional
    public void deleteUnlinked(UUID attachmentId) {
        attachments.findById(attachmentId).ifPresent(attachment -> {
            deleteObjectAfterCommit(attachment.getStorageKey());
            attachments.delete(attachment);
        });
    }

    @EventListener
    public void onDogDeleting(DogDeletingEvent event) {
        for (Attachment attachment : attachments.findAllByDogId(event.dogId())) {
            deleteObjectAfterCommit(attachment.getStorageKey());
        }
    }

    private void deleteObjectAfterCommit(String storageKey) {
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

    private AttachmentDetails toDetails(Attachment attachment) {
        return new AttachmentDetails(
                attachment.getId(),
                attachment.getDogId(),
                attachment.getOwnerId(),
                attachment.getStorageKey(),
                attachment.getMimeType(),
                attachment.getSizeBytes(),
                attachment.getCreatedAt(),
                attachment.getAntivirusCheckedAt(),
                attachment.isMetadataStripped()
        );
    }

    private DogPhotoResponse toPhotoResponse(AttachmentDetails details) {
        S3StorageService.PresignedDownload download = storage.presignGet(details.storageKey());
        return new DogPhotoResponse(
                details.id(),
                details.mimeType(),
                details.sizeBytes(),
                details.createdAt(),
                download.url(),
                download.expiresAt()
        );
    }

    private DogPhotoResponse toPhotoResponse(Attachment attachment) {
        return toPhotoResponse(toDetails(attachment));
    }

    private DetectedFile detect(byte[] bytes) {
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
        if (bytes.length >= 5 && asciiAt(bytes, 0, "%PDF-")) {
            return new DetectedFile("application/pdf", "pdf");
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
}
