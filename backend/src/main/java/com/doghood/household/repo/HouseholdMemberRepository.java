package com.doghood.household.repo;

import com.doghood.household.domain.HouseholdMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HouseholdMemberRepository extends JpaRepository<HouseholdMember, UUID> {

    List<HouseholdMember> findAllByOwnerIdOrderByCreatedAtAsc(UUID ownerId);

    List<HouseholdMember> findAllByMemberUserIdOrderByCreatedAtAsc(UUID memberUserId);

    Optional<HouseholdMember> findByOwnerIdAndMemberUserId(UUID ownerId, UUID memberUserId);

    boolean existsByOwnerIdAndMemberUserId(UUID ownerId, UUID memberUserId);

    List<HouseholdMember> findAllByMemberUserIdAndOwnerIdIn(
            UUID memberUserId,
            Collection<UUID> ownerIds
    );

    long countByOwnerId(UUID ownerId);
}
