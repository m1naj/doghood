package com.doghood.placecomments.repo;

import com.doghood.placecomments.domain.PlaceComment;
import com.doghood.placecomments.domain.PlaceCommentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlaceCommentRepository extends JpaRepository<PlaceComment, UUID> {

    @Query("""
            select comment from PlaceComment comment
            where comment.placeId = :placeId
              and comment.moderationStatus = :status
              and comment.authorId not in :excludedAuthorIds
            """)
    List<PlaceComment> findVisiblePublished(
            @Param("placeId") UUID placeId,
            @Param("status") PlaceCommentStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(comment) from PlaceComment comment
            where comment.placeId = :placeId
              and comment.moderationStatus = :status
              and comment.authorId not in :excludedAuthorIds
            """)
    long countVisiblePublished(
            @Param("placeId") UUID placeId,
            @Param("status") PlaceCommentStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    List<PlaceComment> findAllByPlaceIdAndAuthorIdOrderByCreatedAtDescIdDesc(UUID placeId, UUID authorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select comment from PlaceComment comment where comment.id = :id")
    Optional<PlaceComment> findForUpdate(@Param("id") UUID id);
}
