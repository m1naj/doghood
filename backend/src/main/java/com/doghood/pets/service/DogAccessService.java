package com.doghood.pets.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.household.domain.HouseholdMember;
import com.doghood.household.domain.HouseholdRole;
import com.doghood.household.repo.HouseholdMemberRepository;
import com.doghood.pets.api.exception.DogAccessDeniedException;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.domain.Dog;
import com.doghood.pets.repo.DogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Pet access port for pets and neighbouring modules. The dog's owner has the
 * implicit OWNER role; invited household members get FAMILY_ADMIN or MEMBER.
 * Missing and foreign dogs are indistinguishable to callers (404); a known
 * shared dog without the required role returns 403.
 */
@Service
public class DogAccessService {

    public record DogAccess(
            UUID id,
            String name,
            UUID ownerId,
            HouseholdRole role,
            Instant createdAt
    ) {
        public boolean canEdit() {
            return role.canEditDog();
        }

        public boolean isOwner() {
            return role == HouseholdRole.OWNER;
        }
    }

    /**
     * Minimal dog facts for a lost-pet report that explicitly links a household dog.
     * Exposes only what a public report may show (no notes/birth date).
     */
    public record DogReportPreview(
            UUID id,
            String name,
            String breed,
            String sex,
            UUID photoAttachmentId
    ) {
    }

    private final DogRepository dogs;
    private final HouseholdMemberRepository members;

    public DogAccessService(DogRepository dogs, HouseholdMemberRepository members) {
        this.dogs = dogs;
        this.members = members;
    }

    @Transactional(readOnly = true)
    public Optional<DogAccess> findAccess(UUID userId, UUID dogId) {
        return dogs.findById(dogId).flatMap(dog -> findAccess(userId, dog));
    }

    @Transactional(readOnly = true)
    public DogAccess requireReadAccess(AuthenticatedUser user, UUID dogId) {
        return findAccess(user.userId(), dogId).orElseThrow(DogNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public DogAccess requireWriteAccess(AuthenticatedUser user, UUID dogId) {
        DogAccess access = requireReadAccess(user, dogId);
        if (!access.canEdit()) {
            throw new DogAccessDeniedException();
        }
        return access;
    }

    @Transactional(readOnly = true)
    public DogAccess requireOwnerAccess(AuthenticatedUser user, UUID dogId) {
        DogAccess access = requireReadAccess(user, dogId);
        if (!access.isOwner()) {
            throw new DogAccessDeniedException();
        }
        return access;
    }

    @Transactional(readOnly = true)
    public List<DogAccess> listAccessibleDogs(AuthenticatedUser user) {
        List<DogAccess> result = new ArrayList<>();
        for (Dog dog : dogs.findAllByOwnerIdOrderByCreatedAtDescNameAsc(user.userId())) {
            result.add(toAccess(dog, HouseholdRole.OWNER));
        }
        List<HouseholdMember> memberships =
                members.findAllByMemberUserIdOrderByCreatedAtAsc(user.userId());
        Map<UUID, HouseholdRole> sharedRoles = new HashMap<>();
        for (HouseholdMember membership : memberships) {
            if (!membership.getOwnerId().equals(user.userId())) {
                sharedRoles.put(membership.getOwnerId(), membership.getRole());
            }
        }
        if (!sharedRoles.isEmpty()) {
            for (Dog dog : dogs.findAllByOwnerIdIn(sharedRoles.keySet())) {
                HouseholdRole role = sharedRoles.get(dog.getOwnerId());
                if (role != null) {
                    result.add(toAccess(dog, role));
                }
            }
        }
        result.sort(Comparator
                .comparing(DogAccess::createdAt, Comparator.reverseOrder())
                .thenComparing(DogAccess::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }

    @Transactional(readOnly = true)
    public Set<UUID> accessibleDogIds(UUID userId, Collection<UUID> dogIds) {
        if (dogIds == null || dogIds.isEmpty()) {
            return Set.of();
        }
        Set<UUID> accessible = new HashSet<>();
        Set<UUID> foreignOwnerIds = new HashSet<>();
        for (Dog dog : dogs.findAllById(dogIds)) {
            if (dog.getOwnerId().equals(userId)) {
                accessible.add(dog.getId());
            } else {
                foreignOwnerIds.add(dog.getOwnerId());
            }
        }
        if (!foreignOwnerIds.isEmpty()) {
            for (HouseholdMember membership : members.findAllByMemberUserIdAndOwnerIdIn(
                    userId, foreignOwnerIds)) {
                for (Dog dog : dogs.findAllById(dogIds)) {
                    if (dog.getOwnerId().equals(membership.getOwnerId())) {
                        accessible.add(dog.getId());
                    }
                }
            }
        }
        return accessible;
    }

    @Transactional(readOnly = true)
    public Map<UUID, DogReportPreview> findReportPreviews(Collection<UUID> dogIds) {
        if (dogIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, DogReportPreview> result = new HashMap<>();
        for (Dog dog : dogs.findAllById(dogIds)) {
            result.put(dog.getId(), new DogReportPreview(
                    dog.getId(),
                    dog.getName(),
                    dog.getBreed(),
                    dog.getSex().name(),
                    dog.getPhotoAttachmentId()
            ));
        }
        return result;
    }

    private Optional<DogAccess> findAccess(UUID userId, Dog dog) {
        if (dog.getOwnerId().equals(userId)) {
            return Optional.of(toAccess(dog, HouseholdRole.OWNER));
        }
        return members.findByOwnerIdAndMemberUserId(dog.getOwnerId(), userId)
                .map(membership -> toAccess(dog, membership.getRole()));
    }

    private static DogAccess toAccess(Dog dog, HouseholdRole role) {
        return new DogAccess(
                dog.getId(),
                dog.getName(),
                dog.getOwnerId(),
                role,
                dog.getCreatedAt()
        );
    }
}
