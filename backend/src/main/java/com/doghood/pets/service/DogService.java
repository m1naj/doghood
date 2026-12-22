package com.doghood.pets.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.pets.api.dto.DogProfileRequest;
import com.doghood.pets.api.dto.DogResponse;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.domain.Dog;
import com.doghood.pets.domain.DogSex;
import com.doghood.pets.repo.DogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class DogService {

    private final DogRepository dogs;

    public DogService(DogRepository dogs) {
        this.dogs = dogs;
    }

    @Transactional
    public DogResponse create(AuthenticatedUser owner, DogProfileRequest request) {
        Instant now = Instant.now();
        Dog dog = new Dog(
                UUID.randomUUID(),
                owner.userId(),
                normalizeName(request.name()),
                normalizeOptional(request.breed()),
                request.birthDate(),
                sexFrom(request.sex()),
                normalizeOptional(request.notes()),
                now
        );

        return toResponse(dogs.save(dog));
    }

    @Transactional(readOnly = true)
    public List<DogResponse> listForOwner(AuthenticatedUser owner) {
        return dogs.findAllByOwnerIdOrderByCreatedAtDescNameAsc(owner.userId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public DogResponse getForOwner(AuthenticatedUser owner, UUID dogId) {
        return toResponse(requireOwnedDog(owner, dogId));
    }

    @Transactional
    public DogResponse updateForOwner(AuthenticatedUser owner, UUID dogId, DogProfileRequest request) {
        Dog dog = requireOwnedDog(owner, dogId);
        dog.update(
                normalizeName(request.name()),
                normalizeOptional(request.breed()),
                request.birthDate(),
                sexFrom(request.sex()),
                normalizeOptional(request.notes()),
                Instant.now()
        );
        return toResponse(dog);
    }

    @Transactional
    public void deleteForOwner(AuthenticatedUser owner, UUID dogId) {
        Dog dog = requireOwnedDog(owner, dogId);
        dogs.delete(dog);
    }

    private Dog requireOwnedDog(AuthenticatedUser owner, UUID dogId) {
        // A missing dog and another owner's dog look identical to callers.
        // This prevents pet-id enumeration and IDOR.
        return dogs.findByIdAndOwnerId(dogId, owner.userId())
                .orElseThrow(DogNotFoundException::new);
    }

    private DogSex sexFrom(String value) {
        if (value == null || value.isBlank()) {
            return DogSex.UNKNOWN;
        }
        return DogSex.valueOf(value.toUpperCase(Locale.ROOT));
    }

    private String normalizeName(String value) {
        return value.trim();
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private DogResponse toResponse(Dog dog) {
        return new DogResponse(
                dog.getId(),
                dog.getName(),
                dog.getBreed(),
                dog.getBirthDate(),
                dog.getSex().name(),
                dog.getNotes(),
                dog.getCreatedAt(),
                dog.getUpdatedAt()
        );
    }
}
