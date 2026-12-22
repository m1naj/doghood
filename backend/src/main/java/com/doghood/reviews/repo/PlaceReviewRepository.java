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

    List<PlaceReview> findByPlaceIdAndModerationStatus(
            UUID placeId,
            ReviewModerationStatus moderationStatus,
            Pageable pageable
    );

    long countByPlaceIdAndModerationStatus(UUID placeId, ReviewModerationStatus moderationStatus);

    @Query("""
            select avg(review.rating) from PlaceReview review
            where review.placeId = :placeId and review.moderationStatus = :status
            """)
    Double averageRating(
            @Param("placeId") UUID placeId,
            @Param("status") ReviewModerationStatus status
    );
}
