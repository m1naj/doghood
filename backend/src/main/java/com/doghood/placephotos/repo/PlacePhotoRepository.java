package com.doghood.placephotos.repo;

import com.doghood.placephotos.domain.PlacePhoto;
import com.doghood.placephotos.domain.PlacePhotoStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlacePhotoRepository extends JpaRepository<PlacePhoto, UUID> {

    @Query("""
            select photo from PlacePhoto photo
            where photo.placeId = :placeId
              and photo.moderationStatus = :status
            order by photo.publishedAt desc, photo.id desc
            """)
    List<PlacePhoto> findPublished(
            @Param("placeId") UUID placeId,
            @Param("status") PlacePhotoStatus status,
            Pageable pageable
    );

    long countByPlaceIdAndModerationStatus(UUID placeId, PlacePhotoStatus status);

    @Query("""
            select count(photo) from PlacePhoto photo
            where photo.placeId = :placeId
              and photo.moderationStatus in :statuses
            """)
    long countActive(@Param("placeId") UUID placeId, @Param("statuses") Collection<PlacePhotoStatus> statuses);

    List<PlacePhoto> findAllByPlaceIdAndAuthorIdOrderByCreatedAtDescIdDesc(UUID placeId, UUID authorId);

    List<PlacePhoto> findAllByPlaceIdAndModerationStatusOrderByCreatedAtAscIdAsc(
            UUID placeId, PlacePhotoStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select photo from PlacePhoto photo where photo.id = :id")
    Optional<PlacePhoto> findForUpdate(@Param("id") UUID id);
}
