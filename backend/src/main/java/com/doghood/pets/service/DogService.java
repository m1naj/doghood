package com.doghood.pets.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.pets.api.dto.DogPhotoResponse;
import com.doghood.pets.api.dto.DogProfileRequest;
import com.doghood.pets.api.dto.DogResponse;
import com.doghood.pets.api.dto.DogVisibilityRequest;
import com.doghood.pets.api.dto.PublicDogResponse;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.domain.Dog;
import com.doghood.pets.domain.DogSex;
import com.doghood.pets.repo.DogRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DogService {

    private final DogRepository dogs;
    private final ApplicationEventPublisher events;
    private final DogPhotoGateway photos;

    public DogService(
            DogRepository dogs,
            ApplicationEventPublisher events,
            DogPhotoGateway photos
    ) {
        this.dogs = dogs;
        this.events = events;
        this.photos = photos;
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

        return toResponse(dogs.save(dog), null);
    }

    @Transactional(readOnly = true)
    public List<DogResponse> listForOwner(AuthenticatedUser owner) {
        List<Dog> owned = dogs.findAllByOwnerIdOrderByCreatedAtDescNameAsc(owner.userId());
        Set<UUID> photoIds = owned.stream()
                .map(Dog::getPhotoAttachmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, DogPhotoResponse> photosById = photos.findOwnedPhotos(owner, photoIds);
        return owned.stream()
                .map(dog -> toResponse(dog, photoFor(dog, photosById)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DogResponse getForOwner(AuthenticatedUser owner, UUID dogId) {
        Dog dog = requireOwnedDog(owner, dogId);
        return toResponse(dog, loadOwnedPhoto(owner, dog));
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
        dogs.saveAndFlush(dog);
        return toResponse(dog, loadOwnedPhoto(owner, dog));
    }

    @Transactional
    public DogResponse updateVisibility(
            AuthenticatedUser owner,
            UUID dogId,
            DogVisibilityRequest request
    ) {
        Dog dog = requireOwnedDog(owner, dogId);
        dog.setPublicProfile(Boolean.TRUE.equals(request.publicProfile()), Instant.now());
        dogs.saveAndFlush(dog);
        return toResponse(dog, loadOwnedPhoto(owner, dog));
    }

    @Transactional
    public DogResponse uploadPhoto(AuthenticatedUser owner, UUID dogId, MultipartFile file) {
        Dog dog = requireOwnedDog(owner, dogId);
        UUID previousPhotoId = dog.getPhotoAttachmentId();

        DogPhotoResponse uploaded = photos.storeProfilePhoto(owner, dogId, file);
        dog.changePhoto(uploaded.id(), Instant.now());
        dogs.saveAndFlush(dog);

        if (previousPhotoId != null && !previousPhotoId.equals(uploaded.id())) {
            photos.release(previousPhotoId);
        }
        return toResponse(dog, uploaded);
    }

    @Transactional
    public void removePhoto(AuthenticatedUser owner, UUID dogId) {
        Dog dog = requireOwnedDog(owner, dogId);
        UUID previousPhotoId = dog.getPhotoAttachmentId();
        if (previousPhotoId == null) {
            return;
        }
        dog.changePhoto(null, Instant.now());
        dogs.saveAndFlush(dog);
        photos.release(previousPhotoId);
    }

    /**
     * Read-only card for another authenticated user. A missing dog and a dog whose
     * owner has not enabled the public profile are indistinguishable (404).
     */
    @Transactional(readOnly = true)
    public PublicDogResponse getPublicProfile(UUID dogId) {
        Dog dog = dogs.findByIdAndPublicProfileTrue(dogId)
                .orElseThrow(DogNotFoundException::new);
        DogPhotoResponse photo = dog.getPhotoAttachmentId() == null
                ? null
                : photos.findPublicDogPhoto(dog.getId(), dog.getPhotoAttachmentId());
        return new PublicDogResponse(
                dog.getId(),
                dog.getName(),
                dog.getBreed(),
                dog.getSex().name(),
                ageMonths(dog.getBirthDate()),
                photo
        );
    }

    @Transactional
    public void deleteForOwner(AuthenticatedUser owner, UUID dogId) {
        Dog dog = requireOwnedDog(owner, dogId);
        events.publishEvent(new DogDeletingEvent(dog.getId()));
        dogs.delete(dog);
    }

    private Dog requireOwnedDog(AuthenticatedUser owner, UUID dogId) {
        // A missing dog and another owner's dog look identical to callers.
        // This prevents pet-id enumeration and IDOR.
        return dogs.findByIdAndOwnerId(dogId, owner.userId())
                .orElseThrow(DogNotFoundException::new);
    }

    private DogPhotoResponse loadOwnedPhoto(AuthenticatedUser owner, Dog dog) {
        if (dog.getPhotoAttachmentId() == null) {
            return null;
        }
        return photos.findOwnedPhoto(owner, dog.getPhotoAttachmentId());
    }

    private static DogPhotoResponse photoFor(Dog dog, Map<UUID, DogPhotoResponse> photosById) {
        if (dog.getPhotoAttachmentId() == null) {
            return null;
        }
        return photosById.get(dog.getPhotoAttachmentId());
    }

    private static Integer ageMonths(LocalDate birthDate) {
        if (birthDate == null) {
            return null;
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (birthDate.isAfter(today)) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.MONTHS.between(birthDate, today));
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

    private DogResponse toResponse(Dog dog, DogPhotoResponse photo) {
        return new DogResponse(
                dog.getId(),
                dog.getName(),
                dog.getBreed(),
                dog.getBirthDate(),
                dog.getSex().name(),
                dog.getNotes(),
                dog.isPublicProfile(),
                photo,
                dog.getCreatedAt(),
                dog.getUpdatedAt()
        );
    }
}
