package com.doghood.reviews.repo;

import com.doghood.reviews.domain.PlaceReview;
import com.doghood.reviews.domain.ReviewModerationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlaceReviewRepository extends JpaRepository<PlaceReview, UUID> {

    Optional<PlaceReview> findByPlaceIdAndUserId(UUID placeId, UUID userId);

    boolean existsByPlaceIdAndUserId(UUID placeId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select review from PlaceReview review where review.id = :id")
    Optional<PlaceReview> findForUpdate(@Param("id") UUID id);

    @Query("""
            select review from PlaceReview review
            where review.placeId = :placeId
              and review.moderationStatus = :status
              and review.userId not in :excludedAuthorIds
            """)
    List<PlaceReview> findVisiblePublished(
            @Param("placeId") UUID placeId,
            @Param("status") ReviewModerationStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(review) from PlaceReview review
            where review.placeId = :placeId
              and review.moderationStatus = :status
              and review.userId not in :excludedAuthorIds
            """)
    long countVisiblePublished(
            @Param("placeId") UUID placeId,
            @Param("status") ReviewModerationStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    @Query("""
            select avg(review.rating) from PlaceReview review
            where review.placeId = :placeId
              and review.moderationStatus = :status
              and review.userId not in :excludedAuthorIds
            """)
    Double averageVisibleRating(
            @Param("placeId") UUID placeId,
            @Param("status") ReviewModerationStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );
}
