package com.doghood.attachments.repo;

import com.doghood.attachments.domain.Attachment;
import com.doghood.attachments.domain.AttachmentPurpose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

    Optional<Attachment> findByIdAndOwnerId(UUID id, UUID ownerId);

    Optional<Attachment> findByIdAndOwnerIdAndDogId(UUID id, UUID ownerId, UUID dogId);

    Optional<Attachment> findByIdAndDogIdAndPurpose(UUID id, UUID dogId, AttachmentPurpose purpose);

    List<Attachment> findAllByIdInAndOwnerId(Collection<UUID> ids, UUID ownerId);

    List<Attachment> findAllByIdInAndOwnerIdAndPurpose(
            Collection<UUID> ids,
            UUID ownerId,
            AttachmentPurpose purpose
    );

    List<Attachment> findAllByIdInAndPurpose(
            Collection<UUID> ids,
            AttachmentPurpose purpose
    );

    List<Attachment> findAllByIdInAndDogIdAndPurpose(
            Collection<UUID> ids,
            UUID dogId,
            AttachmentPurpose purpose
    );

    List<Attachment> findAllByDogId(UUID dogId);
}
