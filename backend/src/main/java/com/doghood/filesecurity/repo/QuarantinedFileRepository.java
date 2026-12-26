package com.doghood.filesecurity.repo;

import com.doghood.filesecurity.domain.QuarantinedFile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuarantinedFileRepository extends JpaRepository<QuarantinedFile, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select file from QuarantinedFile file where file.id = :id")
    Optional<QuarantinedFile> findForUpdate(@Param("id") UUID id);

    List<QuarantinedFile> findAllByDogId(UUID dogId);

    List<QuarantinedFile> findAllByCommunityPostId(UUID communityPostId);

    List<QuarantinedFile> findAllByAvatarUserId(UUID avatarUserId);

    List<QuarantinedFile> findAllByCommunityCommentId(UUID communityCommentId);

    List<QuarantinedFile> findAllByPlaceId(UUID placeId);
}
