package com.doghood.filesecurity.service;

import com.doghood.filesecurity.api.dto.QuarantinePurgeResponse;
import com.doghood.filesecurity.api.exception.QuarantineConflictException;
import com.doghood.filesecurity.api.exception.QuarantineFileNotFoundException;
import com.doghood.filesecurity.domain.QuarantineStatus;
import com.doghood.filesecurity.domain.QuarantinedFile;
import com.doghood.filesecurity.repo.QuarantinedFileRepository;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.community.service.CommunityCommentDeletingEvent;
import com.doghood.community.service.CommunityPostDeletingEvent;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.service.AuditLogService;
import com.doghood.pets.service.DogDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Isolated storage for infected uploads. Objects are placed under a private
 * "quarantine/" prefix in the same private bucket and are never exposed via
 * signed URLs; only metadata is shown to ADMINs and purging deletes the object.
 */
@Service
public class QuarantineService {

    private static final String KEY_PREFIX = "quarantine/";

    private final QuarantinedFileRepository quarantine;
    private final S3StorageService storage;
    private final AuditLogService audit;

    public QuarantineService(
            QuarantinedFileRepository quarantine,
            S3StorageService storage,
            AuditLogService audit
    ) {
        this.quarantine = quarantine;
        this.storage = storage;
        this.audit = audit;
    }

    /**
     * Stores the rejected object and its metadata in a separate transaction so it
     * survives the outer upload transaction rollback caused by FileInfectedException.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quarantine(
            UUID ownerId,
            UUID dogId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        store(ownerId, dogId, null, null, null, null, null, rawBytes, mimeType, extension, signature);
    }

    /**
     * Stores an infected report-photo upload (no dog profile is linked to FOUND
     * reports or LOST reports without a profile). Never exposes a download URL.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quarantineForLostPetReport(
            UUID ownerId,
            UUID lostPetReportId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        store(ownerId, null, lostPetReportId, null, null, null, null, rawBytes, mimeType, extension, signature);
    }

    /**
     * Stores an infected community-post photo upload. The post row must not be
     * locked by the caller because this runs in a new transaction and checks
     * the community_post_id foreign key.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quarantineForCommunityPost(
            UUID ownerId,
            UUID communityPostId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        store(ownerId, null, null, communityPostId, null, null, null, rawBytes, mimeType, extension, signature);
    }

    /** Stores an infected profile-avatar upload against the account id. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quarantineForAvatar(
            UUID ownerId,
            UUID avatarUserId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        store(ownerId, null, null, null, avatarUserId, null, null, rawBytes, mimeType, extension, signature);
    }

    /** Stores an infected community-comment photo upload against the comment. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quarantineForCommunityComment(
            UUID ownerId,
            UUID communityCommentId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        store(ownerId, null, null, null, null, communityCommentId, null,
                rawBytes, mimeType, extension, signature);
    }

    /** Stores an infected place-photo upload against the place card. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void quarantineForPlacePhoto(
            UUID ownerId,
            UUID placeId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        store(ownerId, null, null, null, null, null, placeId,
                rawBytes, mimeType, extension, signature);
    }

    private void store(
            UUID ownerId,
            UUID dogId,
            UUID lostPetReportId,
            UUID communityPostId,
            UUID avatarUserId,
            UUID communityCommentId,
            UUID placeId,
            byte[] rawBytes,
            String mimeType,
            String extension,
            String signature
    ) {
        UUID id = UUID.randomUUID();
        String storageKey = KEY_PREFIX + id + "." + extension;
        storage.put(storageKey, rawBytes, mimeType);
        try {
            quarantine.saveAndFlush(new QuarantinedFile(
                    id,
                    ownerId,
                    dogId,
                    lostPetReportId,
                    communityPostId,
                    avatarUserId,
                    communityCommentId,
                    placeId,
                    storageKey,
                    mimeType,
                    rawBytes.length,
                    normalizeSignature(signature),
                    Instant.now()
            ));
        } catch (RuntimeException exception) {
            storage.deleteQuietly(storageKey);
            throw exception;
        }
    }

    @Transactional
    public QuarantinePurgeResponse purge(UUID adminId, UUID quarantineId) {
        QuarantinedFile file = quarantine.findForUpdate(quarantineId)
                .orElseThrow(QuarantineFileNotFoundException::new);
        if (file.getStatus() != QuarantineStatus.QUARANTINED) {
            throw new QuarantineConflictException();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        file.markPurged(adminId, now);
        quarantine.save(file);
        audit.record(
                adminId,
                ModerationActionType.QUARANTINE_PURGED,
                ModerationTargetType.QUARANTINE_FILE,
                file.getId(),
                null,
                now
        );
        deleteAfterCommit(file.getStorageKey());
        return new QuarantinePurgeResponse(file.getId(), file.getStatus(), now);
    }

    @EventListener
    public void onDogDeleting(DogDeletingEvent event) {
        for (QuarantinedFile file : quarantine.findAllByDogId(event.dogId())) {
            deleteAfterCommit(file.getStorageKey());
        }
    }

    @EventListener
    public void onCommunityPostDeleting(CommunityPostDeletingEvent event) {
        for (QuarantinedFile file : quarantine.findAllByCommunityPostId(event.postId())) {
            deleteAfterCommit(file.getStorageKey());
        }
    }

    @EventListener
    public void onCommunityCommentDeleting(CommunityCommentDeletingEvent event) {
        for (QuarantinedFile file : quarantine.findAllByCommunityCommentId(event.commentId())) {
            deleteAfterCommit(file.getStorageKey());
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

    private static String normalizeSignature(String raw) {
        if (raw == null) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < raw.length() && builder.length() < 200; index++) {
            char value = raw.charAt(index);
            builder.append(value >= 0x20 && value <= 0x7E ? value : '?');
        }
        String normalized = builder.toString().trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
