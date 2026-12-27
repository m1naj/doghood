package com.doghood.gallery.service;

import com.doghood.attachments.api.dto.AttachmentResponse;
import com.doghood.attachments.service.AttachmentService;
import com.doghood.attachments.service.AttachmentService.AttachmentDetails;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.gallery.api.dto.GalleryPhotoResponse;
import com.doghood.gallery.api.exception.GalleryPhotoNotFoundException;
import com.doghood.gallery.api.exception.GalleryValidationException;
import com.doghood.gallery.domain.DogGalleryPhoto;
import com.doghood.gallery.repo.DogGalleryPhotoRepository;
import com.doghood.pets.service.DogAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Private pet photo gallery. All household roles can read; OWNER and
 * FAMILY_ADMIN can add and delete. Missing/foreign dogs are 404 from
 * DogAccessService; images go through the hardened attachment pipeline.
 */
@Service
public class DogGalleryService {

    private static final int MAX_CAPTION_LENGTH = 300;

    private final DogGalleryPhotoRepository gallery;
    private final AttachmentService attachments;
    private final DogAccessService dogs;

    public DogGalleryService(
            DogGalleryPhotoRepository gallery,
            AttachmentService attachments,
            DogAccessService dogs
    ) {
        this.gallery = gallery;
        this.attachments = attachments;
        this.dogs = dogs;
    }

    @Transactional(readOnly = true)
    public List<GalleryPhotoResponse> list(AuthenticatedUser caller, UUID dogId) {
        dogs.requireReadAccess(caller, dogId);
        List<DogGalleryPhoto> rows = gallery.findAllByDogIdOrderByCapturedOnDescCreatedAtDescIdDesc(dogId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, AttachmentDetails> files = attachments.findGalleryAttachments(
                dogId,
                rows.stream().map(DogGalleryPhoto::getAttachmentId).toList()
        );
        List<GalleryPhotoResponse> result = new ArrayList<>(rows.size());
        for (DogGalleryPhoto row : rows) {
            AttachmentDetails file = files.get(row.getAttachmentId());
            if (file == null) {
                continue;
            }
            result.add(toResponse(row, attachments.toResponse(file)));
        }
        return result;
    }

    @Transactional
    public GalleryPhotoResponse upload(
            AuthenticatedUser caller,
            UUID dogId,
            MultipartFile file,
            String caption,
            LocalDate capturedOn
    ) {
        dogs.requireWriteAccess(caller, dogId);
        String normalizedCaption = normalizeCaption(caption);
        LocalDate normalizedDate = capturedOn == null ? LocalDate.now(ZoneOffset.UTC) : capturedOn;
        if (normalizedDate.isAfter(LocalDate.now(ZoneOffset.UTC).plusDays(1))) {
            throw new GalleryValidationException();
        }

        AttachmentDetails stored = attachments.storeGalleryPhoto(caller, dogId, file);
        Instant now = Instant.now();
        DogGalleryPhoto row = new DogGalleryPhoto(
                UUID.randomUUID(),
                dogId,
                stored.id(),
                normalizedCaption,
                normalizedDate,
                caller.userId(),
                now
        );
        try {
            gallery.saveAndFlush(row);
        } catch (RuntimeException exception) {
            attachments.deleteUnlinked(stored.id());
            throw exception;
        }
        return toResponse(row, attachments.toResponse(stored));
    }

    @Transactional
    public void delete(AuthenticatedUser caller, UUID dogId, UUID photoId) {
        dogs.requireWriteAccess(caller, dogId);
        DogGalleryPhoto row = gallery.findByIdAndDogId(photoId, dogId)
                .orElseThrow(GalleryPhotoNotFoundException::new);
        gallery.delete(row);
        gallery.flush();
        attachments.deleteUnlinked(row.getAttachmentId());
    }

    private static String normalizeCaption(String caption) {
        if (caption == null) {
            return null;
        }
        String trimmed = caption.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_CAPTION_LENGTH) {
            throw new GalleryValidationException();
        }
        return trimmed;
    }

    private static GalleryPhotoResponse toResponse(DogGalleryPhoto row, AttachmentResponse attachment) {
        return new GalleryPhotoResponse(
                row.getId(),
                row.getDogId(),
                row.getAttachmentId(),
                row.getCaption(),
                row.getCapturedOn(),
                row.getCreatedAt(),
                attachment.mimeType(),
                attachment.sizeBytes(),
                attachment.downloadUrl(),
                attachment.downloadUrlExpiresAt()
        );
    }
}
