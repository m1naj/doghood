package com.doghood.pets.repo;

import com.doghood.pets.domain.Dog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DogRepository extends JpaRepository<Dog, UUID> {

    List<Dog> findAllByOwnerIdOrderByCreatedAtDescNameAsc(UUID ownerId);

    List<Dog> findAllByOwnerIdIn(Collection<UUID> ownerIds);

    Optional<Dog> findByIdAndOwnerId(UUID id, UUID ownerId);

    Optional<Dog> findByIdAndPublicProfileTrue(UUID id);

    @Query(value = """
            SELECT d.* FROM dogs d
            JOIN app_users u ON u.id = d.owner_id
            WHERE d.id = :id
              AND d.public_profile = true
              AND u.enabled = true
              AND u.deleted_at IS NULL
            """, nativeQuery = true)
    Optional<Dog> findPublicCardById(@Param("id") UUID id);

    @Query(value = """
            SELECT d.* FROM dogs d
            JOIN owner_profiles p ON p.user_id = d.owner_id
            JOIN app_users u ON u.id = d.owner_id
            WHERE d.public_profile = true
              AND p.city_id = :cityId
              AND p.onboarding_completed_at IS NOT NULL
              AND u.enabled = true
              AND u.deleted_at IS NULL
              AND (CAST(:viewerId AS uuid) IS NULL OR NOT EXISTS (
                  SELECT 1 FROM user_blocks ub
                  WHERE (ub.blocker_id = CAST(:viewerId AS uuid) AND ub.blocked_id = d.owner_id)
                     OR (ub.blocker_id = d.owner_id AND ub.blocked_id = CAST(:viewerId AS uuid))
              ))
              AND (CAST(:sex AS varchar) IS NULL
                   OR (d.public_show_sex = true AND d.sex = CAST(:sex AS varchar)))
              AND (CAST(:pattern AS text) IS NULL
                   OR d.name ILIKE CAST(:pattern AS text) ESCAPE '\\'
                   OR (d.public_show_breed = true
                       AND coalesce(d.breed, '') ILIKE CAST(:pattern AS text) ESCAPE '\\'))
            ORDER BY d.name ASC, d.id ASC
            LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<Dog> searchPublicCards(
            @Param("cityId") UUID cityId,
            @Param("sex") String sex,
            @Param("pattern") String pattern,
            @Param("viewerId") UUID viewerId,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query(value = """
            SELECT count(*) FROM dogs d
            JOIN owner_profiles p ON p.user_id = d.owner_id
            JOIN app_users u ON u.id = d.owner_id
            WHERE d.public_profile = true
              AND p.city_id = :cityId
              AND p.onboarding_completed_at IS NOT NULL
              AND u.enabled = true
              AND u.deleted_at IS NULL
              AND (CAST(:viewerId AS uuid) IS NULL OR NOT EXISTS (
                  SELECT 1 FROM user_blocks ub
                  WHERE (ub.blocker_id = CAST(:viewerId AS uuid) AND ub.blocked_id = d.owner_id)
                     OR (ub.blocker_id = d.owner_id AND ub.blocked_id = CAST(:viewerId AS uuid))
              ))
              AND (CAST(:sex AS varchar) IS NULL
                   OR (d.public_show_sex = true AND d.sex = CAST(:sex AS varchar)))
              AND (CAST(:pattern AS text) IS NULL
                   OR d.name ILIKE CAST(:pattern AS text) ESCAPE '\\'
                   OR (d.public_show_breed = true
                       AND coalesce(d.breed, '') ILIKE CAST(:pattern AS text) ESCAPE '\\'))
            """, nativeQuery = true)
    long countPublicCards(
            @Param("cityId") UUID cityId,
            @Param("sex") String sex,
            @Param("pattern") String pattern,
            @Param("viewerId") UUID viewerId
    );
}
