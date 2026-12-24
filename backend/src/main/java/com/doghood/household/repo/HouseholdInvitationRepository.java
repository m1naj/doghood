package com.doghood.household.repo;

import com.doghood.household.domain.HouseholdInvitation;
import com.doghood.household.domain.HouseholdInvitationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HouseholdInvitationRepository extends JpaRepository<HouseholdInvitation, UUID> {

    List<HouseholdInvitation> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    List<HouseholdInvitation> findAllByOwnerIdAndInviteeEmailAndStatus(
            UUID ownerId,
            String inviteeEmail,
            HouseholdInvitationStatus status
    );

    List<HouseholdInvitation> findAllByOwnerIdAndStatus(
            UUID ownerId,
            HouseholdInvitationStatus status
    );

    Optional<HouseholdInvitation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from HouseholdInvitation invitation where invitation.tokenHash = :hash")
    Optional<HouseholdInvitation> findByTokenHashForUpdate(@Param("hash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from HouseholdInvitation invitation where invitation.id = :id")
    Optional<HouseholdInvitation> findByIdForUpdate(@Param("id") UUID id);

    long countByOwnerIdAndStatus(UUID ownerId, HouseholdInvitationStatus status);
}
