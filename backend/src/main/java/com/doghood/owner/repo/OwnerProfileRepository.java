package com.doghood.owner.repo;

import com.doghood.owner.domain.OwnerProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerProfileRepository extends JpaRepository<OwnerProfile, UUID> {

    Optional<OwnerProfile> findByUserId(UUID userId);

    @Query("""
            select profile from OwnerProfile profile
            join fetch profile.user user
            where profile.username = :username
            """)
    Optional<OwnerProfile> findByUsernameWithUser(@Param("username") String username);

    @Query("""
            select profile from OwnerProfile profile
            join fetch profile.user user
            where profile.user.id in :userIds
            """)
    List<OwnerProfile> findAllByUserIdInWithUser(@Param("userIds") Collection<UUID> userIds);

    boolean existsByUsername(String username);

    boolean existsByUsernameAndUserIdNot(String username, UUID userId);

    @Query("""
            select profile.user.id from OwnerProfile profile
            where profile.city.id = :cityId
              and profile.onboardingCompletedAt is not null
            """)
    List<UUID> findOnboardedUserIdsByCityId(@Param("cityId") UUID cityId);
}
