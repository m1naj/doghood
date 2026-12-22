package com.doghood.pets.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.domain.Dog;
import com.doghood.pets.repo.DogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Read-only pet access port for neighbouring modules (health, attachments, reminders).
 * Missing and foreign dogs are indistinguishable to callers.
 */
@Service
public class DogAccessService {

    public record OwnedDog(UUID id, String name) {
    }

    private final DogRepository dogs;

    public DogAccessService(DogRepository dogs) {
        this.dogs = dogs;
    }

    @Transactional(readOnly = true)
    public OwnedDog requireOwnedDog(AuthenticatedUser owner, UUID dogId) {
        return dogs.findByIdAndOwnerId(dogId, owner.userId())
                .map(DogAccessService::toOwnedDog)
                .orElseThrow(DogNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public List<OwnedDog> listOwnedDogs(AuthenticatedUser owner) {
        return dogs.findAllByOwnerIdOrderByCreatedAtDescNameAsc(owner.userId()).stream()
                .map(DogAccessService::toOwnedDog)
                .toList();
    }

    private static OwnedDog toOwnedDog(Dog dog) {
        return new OwnedDog(dog.getId(), dog.getName());
    }
}
