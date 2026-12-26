package com.doghood.community.repo;

import com.doghood.community.domain.CommunityComment;
import com.doghood.community.domain.CommunityCommentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityCommentRepository extends JpaRepository<CommunityComment, UUID> {

    @Query("""
            select comment from CommunityComment comment
            where comment.postId = :postId
              and comment.status = :status
              and comment.authorId not in :excludedAuthorIds
            """)
    List<CommunityComment> findVisiblePublished(
            @Param("postId") UUID postId,
            @Param("status") CommunityCommentStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(comment) from CommunityComment comment
            where comment.postId = :postId
              and comment.status = :status
              and comment.authorId not in :excludedAuthorIds
            """)
    long countVisiblePublished(
            @Param("postId") UUID postId,
            @Param("status") CommunityCommentStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    List<CommunityComment> findAllByAuthorIdOrderByCreatedAtDescIdDesc(UUID authorId);

    List<CommunityComment> findAllByPostId(UUID postId);

    long countByStatus(CommunityCommentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select comment from CommunityComment comment where comment.id = :id")
    Optional<CommunityComment> findForUpdate(@Param("id") UUID id);
}
