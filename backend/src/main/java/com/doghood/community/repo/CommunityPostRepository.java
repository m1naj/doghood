package com.doghood.community.repo;

import com.doghood.community.domain.CommunityPost;
import com.doghood.community.domain.CommunityPostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityPostRepository extends JpaRepository<CommunityPost, UUID> {

    List<CommunityPost> findByCityIdAndStatus(
            UUID cityId,
            CommunityPostStatus status,
            Pageable pageable
    );

    long countByCityIdAndStatus(UUID cityId, CommunityPostStatus status);

    List<CommunityPost> findAllByAuthorIdOrderByCreatedAtDescIdDesc(UUID authorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select post from CommunityPost post where post.id = :id")
    Optional<CommunityPost> findForUpdate(@Param("id") UUID id);
}
