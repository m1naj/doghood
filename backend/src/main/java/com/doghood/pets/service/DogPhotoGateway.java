package com.doghood.pets.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.pets.api.dto.DogPhotoResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Port used by the pets module to manage the dog's profile photo without
 * depending on the attachments module internals. Implemented by attachment
 * storage after ownership or public-profile checks have already passed.
 */
public interface DogPhotoGateway {

    DogPhotoResponse storeProfilePhoto(AuthenticatedUser owner, UUID dogId, MultipartFile file);

    /**
     * Returns a signed read URL for a photo already linked to a dog the caller can
     * read (owner or household member), or {@code null} if the attachment no longer exists.
     */
    DogPhotoResponse findAccessiblePhoto(AuthenticatedUser caller, UUID photoAttachmentId);

    Map<UUID, DogPhotoResponse> findAccessiblePhotos(
            AuthenticatedUser caller,
            Collection<UUID> photoAttachmentIds
    );

    /**
     * Called only after a dog has been confirmed as public. The attachment is
     * still checked to belong to that dog and to be a profile photo.
     */
    DogPhotoResponse findPublicDogPhoto(UUID dogId, UUID photoAttachmentId);

    /**
     * Called only when a lost-pet report (public or the owner's own response)
     * links the dog; the attachment must still belong to that dog and be a
     * profile photo. This lets the owner share the photo in the report without
     * enabling the dog's public card.
     */
    DogPhotoResponse findReportPhoto(UUID dogId, UUID photoAttachmentId);

    void release(UUID photoAttachmentId);
}
