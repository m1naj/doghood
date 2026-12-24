package com.doghood.pets.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.household.domain.HouseholdRole;
import com.doghood.pets.api.dto.DogPhotoResponse;
import com.doghood.pets.api.dto.DogProfileRequest;
import com.doghood.pets.api.dto.DogResponse;
import com.doghood.pets.api.dto.DogVisibilityRequest;
import com.doghood.pets.api.dto.PublicDogResponse;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.domain.Dog;
import com.doghood.pets.domain.DogSex;
import com.doghood.pets.repo.DogRepository;
import com.doghood.pets.service.DogAccessService.DogAccess;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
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
    private final DogAccessService access;

    public DogService(
            DogRepository dogs,
            ApplicationEventPublisher events,
            DogPhotoGateway photos,
            DogAccessService access
    ) {
        this.dogs = dogs;
        this.events = events;
        this.photos = photos;
        this.access = access;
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

        return toResponse(dogs.save(dog), null, HouseholdRole.OWNER.name());
    }

    @Transactional(readOnly = true)
    public List<DogResponse> listForOwner(AuthenticatedUser caller) {
        List<DogAccess> accessible = access.listAccessibleDogs(caller);
        if (accessible.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = accessible.stream().map(DogAccess::id).toList();
        Map<UUID, Dog> dogsById = new HashMap<>();
        for (Dog dog : dogs.findAllById(ids)) {
            dogsById.put(dog.getId(), dog);
        }
        Set<UUID> photoIds = dogsById.values().stream()
                .map(Dog::getPhotoAttachmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, DogPhotoResponse> photosById = photos.findAccessiblePhotos(caller, photoIds);
        List<DogResponse> result = new ArrayList<>();
        for (DogAccess item : accessible) {
            Dog dog = dogsById.get(item.id());
            if (dog == null) {
                continue;
            }
            result.add(toResponse(dog, photoFor(dog, photosById), item.role().name()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public DogResponse getForOwner(AuthenticatedUser caller, UUID dogId) {
        DogAccess dogAccess = access.requireReadAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);
        return toResponse(dog, loadPhoto(caller, dog), dogAccess.role().name());
    }

    @Transactional
    public DogResponse updateForOwner(AuthenticatedUser caller, UUID dogId, DogProfileRequest request) {
        DogAccess dogAccess = access.requireWriteAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);
        dog.update(
                normalizeName(request.name()),
                normalizeOptional(request.breed()),
                request.birthDate(),
                sexFrom(request.sex()),
                normalizeOptional(request.notes()),
                Instant.now()
        );
        dogs.saveAndFlush(dog);
        return toResponse(dog, loadPhoto(caller, dog), dogAccess.role().name());
    }

    @Transactional
    public DogResponse updateVisibility(
            AuthenticatedUser caller,
            UUID dogId,
            DogVisibilityRequest request
    ) {
        DogAccess dogAccess = access.requireOwnerAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);
        dog.setPublicProfile(Boolean.TRUE.equals(request.publicProfile()), Instant.now());
        dogs.saveAndFlush(dog);
        return toResponse(dog, loadPhoto(caller, dog), dogAccess.role().name());
    }

    @Transactional
    public DogResponse uploadPhoto(AuthenticatedUser caller, UUID dogId, MultipartFile file) {
        DogAccess dogAccess = access.requireWriteAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);
        UUID previousPhotoId = dog.getPhotoAttachmentId();

        DogPhotoResponse uploaded = photos.storeProfilePhoto(caller, dogId, file);
        dog.changePhoto(uploaded.id(), Instant.now());
        dogs.saveAndFlush(dog);

        if (previousPhotoId != null && !previousPhotoId.equals(uploaded.id())) {
            photos.release(previousPhotoId);
        }
        return toResponse(dog, uploaded, dogAccess.role().name());
    }

    @Transactional
    public void removePhoto(AuthenticatedUser caller, UUID dogId) {
        access.requireWriteAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);
        UUID previousPhotoId = dog.getPhotoAttachmentId();
        if (previousPhotoId == null) {
            return;
        }
        dog.changePhoto(null, Instant.now());
        dogs.saveAndFlush(dog);
        photos.release(previousPhotoId);
    }

    /**
     * Read-only card for any visitor. A missing dog and a dog whose owner has not
     * enabled the public profile are indistinguishable (404).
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
    public void deleteForOwner(AuthenticatedUser caller, UUID dogId) {
        access.requireOwnerAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);
        events.publishEvent(new DogDeletingEvent(dog.getId()));
        dogs.delete(dog);
    }

    private DogPhotoResponse loadPhoto(AuthenticatedUser caller, Dog dog) {
        if (dog.getPhotoAttachmentId() == null) {
            return null;
        }
        return photos.findAccessiblePhoto(caller, dog.getPhotoAttachmentId());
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

    private DogResponse toResponse(Dog dog, DogPhotoResponse photo, String accessRole) {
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
                dog.getUpdatedAt(),
                accessRole
        );
    }
}
