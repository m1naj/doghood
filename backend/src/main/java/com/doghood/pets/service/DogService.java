package com.doghood.pets.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.api.CityRequiredException;
import com.doghood.common.moderation.ReportTargetInfo;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.household.domain.HouseholdRole;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.CityRepository;
import com.doghood.owner.api.dto.AuthorSummaryResponse;
import com.doghood.owner.domain.OwnerProfile;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.owner.service.AuthorDirectoryService;
import com.doghood.pets.api.dto.DogPassportRequest;
import com.doghood.pets.api.dto.DogPhotoResponse;
import com.doghood.pets.api.dto.DogProfileRequest;
import com.doghood.pets.api.dto.DogResponse;
import com.doghood.pets.api.dto.DogVisibilityRequest;
import com.doghood.pets.api.dto.PublicDogPageResponse;
import com.doghood.pets.api.dto.PublicDogResponse;
import com.doghood.pets.api.exception.DogNotFoundException;
import com.doghood.pets.api.exception.DogPassportValidationException;
import com.doghood.pets.api.exception.InvalidPublicDogFilterException;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DogService {

    public static final int PUBLIC_DEFAULT_LIMIT = 20;
    public static final int PUBLIC_MAX_LIMIT = 50;
    private static final int PUBLIC_MAX_OFFSET = 10_000;
    private static final int PUBLIC_MAX_QUERY_LENGTH = 80;

    private final DogRepository dogs;
    private final ApplicationEventPublisher events;
    private final DogPhotoGateway photos;
    private final DogAccessService access;
    private final OwnerProfileRepository profiles;
    private final CityRepository cities;
    private final BlockVisibilityService blockVisibility;
    private final AuthorDirectoryService authors;

    public DogService(
            DogRepository dogs,
            ApplicationEventPublisher events,
            DogPhotoGateway photos,
            DogAccessService access,
            OwnerProfileRepository profiles,
            CityRepository cities,
            BlockVisibilityService blockVisibility,
            AuthorDirectoryService authors
    ) {
        this.dogs = dogs;
        this.events = events;
        this.photos = photos;
        this.access = access;
        this.profiles = profiles;
        this.cities = cities;
        this.blockVisibility = blockVisibility;
        this.authors = authors;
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
    public DogResponse updatePassport(
            AuthenticatedUser caller,
            UUID dogId,
            DogPassportRequest request
    ) {
        DogAccess dogAccess = access.requireOwnerAccess(caller, dogId);
        Dog dog = dogs.findById(dogId).orElseThrow(DogNotFoundException::new);

        // Absent/null string fields keep their current value; a blank string
        // clears the field. This keeps partial PATCH toggles from wiping
        // unrelated passport data.
        String coatColor = request.coatColor() == null
                ? dog.getCoatColor() : normalizeOptional(request.coatColor());
        String features = request.distinctiveFeatures() == null
                ? dog.getDistinctiveFeatures() : normalizeOptional(request.distinctiveFeatures());
        String microchip = request.microchip() == null
                ? dog.getMicrochip() : normalizeOptional(request.microchip());
        String publicContact = request.publicContact() == null
                ? dog.getPublicContact() : normalizeOptional(request.publicContact());
        if ((coatColor != null && coatColor.length() > 80)
                || (features != null && features.length() > 500)
                || (microchip != null && microchip.length() > 64)
                || (publicContact != null && publicContact.length() < 2)
                || (publicContact != null && publicContact.length() > 160)) {
            throw new DogPassportValidationException();
        }

        boolean showBreed = request.showBreed() == null
                ? dog.isPublicShowBreed() : request.showBreed();
        boolean showSex = request.showSex() == null
                ? dog.isPublicShowSex() : request.showSex();
        boolean showAge = request.showAge() == null
                ? dog.isPublicShowAge() : request.showAge();
        boolean showPhoto = request.showPhoto() == null
                ? dog.isPublicShowPhoto() : request.showPhoto();
        boolean showColor = request.showColor() == null
                ? dog.isPublicShowColor() : request.showColor();
        boolean showFeatures = request.showFeatures() == null
                ? dog.isPublicShowFeatures() : request.showFeatures();
        boolean showContact = request.showContact() == null
                ? dog.isPublicShowContact() : request.showContact();
        if (showContact && (publicContact == null || publicContact.length() < 2)) {
            throw new DogPassportValidationException();
        }

        dog.updatePassport(
                coatColor,
                features,
                microchip,
                publicContact,
                showBreed,
                showSex,
                showAge,
                showPhoto,
                showColor,
                showFeatures,
                showContact,
                Instant.now()
        );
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
     * Read-only card for any visitor. A missing dog, a dog whose owner has not
     * enabled the public profile, a dog of a blocked/deleted owner and a card
     * hidden by a user-level block are indistinguishable (404).
     */
    @Transactional(readOnly = true)
    public PublicDogResponse getPublicProfile(AuthenticatedUser viewer, UUID dogId) {
        Dog dog = dogs.findPublicCardById(dogId)
                .orElseThrow(DogNotFoundException::new);
        if (viewer != null
                && blockVisibility.hiddenAuthorIds(viewer.userId()).contains(dog.getOwnerId())) {
            throw new DogNotFoundException();
        }
        return toPublicResponse(dog, authorFor(dog.getOwnerId()));
    }

    /**
     * City-scoped directory of opt-in public cards. Guests must pass cityId;
     * authenticated callers fall back to their completed profile city. Blocked
     * or deleted owners, private dogs and cards outside the requested city are
     * never returned. Search matches only name/breed (escaped ILIKE) and sex.
     */
    @Transactional(readOnly = true)
    public PublicDogPageResponse searchPublicProfiles(
            AuthenticatedUser viewer,
            String cityIdRaw,
            String qRaw,
            String sexRaw,
            String limitRaw,
            String offsetRaw
    ) {
        UUID cityId = resolvePublicSearchCity(viewer, cityIdRaw);
        DogSex sex = parsePublicSexFilter(sexRaw);
        String pattern = parsePublicSearchPattern(qRaw);
        int limit = parsePublicLimit(limitRaw);
        int offset = parsePublicOffset(offsetRaw);
        String sexValue = sex == null ? null : sex.name();
        UUID viewerId = viewer == null ? null : viewer.userId();
        List<Dog> rows = dogs.searchPublicCards(
                cityId, sexValue, pattern, viewerId, limit, offset);
        long total = dogs.countPublicCards(cityId, sexValue, pattern, viewerId);
        Map<UUID, AuthorSummaryResponse> authorSummaries = authors.summariesForAuthors(
                rows.stream().map(Dog::getOwnerId).toList());
        List<PublicDogResponse> items = rows.stream()
                .map(dog -> toPublicResponse(dog, authorSummaries.get(dog.getOwnerId())))
                .toList();
        return new PublicDogPageResponse(items, total, limit, offset);
    }

    private AuthorSummaryResponse authorFor(UUID ownerId) {
        return authors.summariesForAuthors(List.of(ownerId)).get(ownerId);
    }

    /** Report target port for public dog cards (P1-5). */
    @Transactional(readOnly = true)
    public Optional<ReportTargetInfo> getReportTarget(UUID dogId) {
        return dogs.findPublicCardById(dogId)
                .map(dog -> new ReportTargetInfo(dog.getId(), dog.getOwnerId(), true));
    }

    /** Block target port for public dog cards (P2-2). */
    @Transactional(readOnly = true)
    public Optional<BlockTargetInfo> getBlockTarget(UUID dogId) {
        return dogs.findPublicCardById(dogId)
                .map(dog -> new BlockTargetInfo(dog.getId(), dog.getOwnerId(), true));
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

    private PublicDogResponse toPublicResponse(Dog dog, AuthorSummaryResponse author) {
        DogPhotoResponse photo = !dog.isPublicShowPhoto() || dog.getPhotoAttachmentId() == null
                ? null
                : photos.findPublicDogPhoto(dog.getId(), dog.getPhotoAttachmentId());
        return new PublicDogResponse(
                dog.getId(),
                dog.getName(),
                dog.isPublicShowBreed() ? dog.getBreed() : null,
                dog.isPublicShowSex() ? dog.getSex().name() : null,
                dog.isPublicShowAge() ? ageMonths(dog.getBirthDate()) : null,
                dog.isPublicShowColor() ? dog.getCoatColor() : null,
                dog.isPublicShowFeatures() ? dog.getDistinctiveFeatures() : null,
                dog.isPublicShowContact() ? dog.getPublicContact() : null,
                photo,
                author
        );
    }

    private UUID resolvePublicSearchCity(AuthenticatedUser viewer, String cityIdRaw) {
        if (cityIdRaw != null && !cityIdRaw.isBlank()) {
            UUID cityId;
            try {
                cityId = UUID.fromString(cityIdRaw.trim());
            } catch (IllegalArgumentException exception) {
                throw new InvalidPublicDogFilterException();
            }
            if (cities.findById(cityId).isEmpty()) {
                throw new InvalidPublicDogFilterException();
            }
            return cityId;
        }
        if (viewer == null) {
            throw new CityRequiredException();
        }
        return profiles.findByUserId(viewer.userId())
                .filter(OwnerProfile::isOnboardingCompleted)
                .map(OwnerProfile::getCity)
                .map(City::getId)
                .orElseThrow(CityRequiredException::new);
    }

    private static DogSex parsePublicSexFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return DogSex.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidPublicDogFilterException();
        }
    }

    private static String parsePublicSearchPattern(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > PUBLIC_MAX_QUERY_LENGTH) {
            throw new InvalidPublicDogFilterException();
        }
        String escaped = trimmed
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static int parsePublicLimit(String raw) {
        if (raw == null) {
            return PUBLIC_DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > PUBLIC_MAX_LIMIT) {
                throw new InvalidPublicDogFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidPublicDogFilterException();
        }
    }

    private static int parsePublicOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > PUBLIC_MAX_OFFSET) {
                throw new InvalidPublicDogFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidPublicDogFilterException();
        }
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
                dog.getCoatColor(),
                dog.getDistinctiveFeatures(),
                dog.getMicrochip(),
                dog.getPublicContact(),
                dog.isPublicShowBreed(),
                dog.isPublicShowSex(),
                dog.isPublicShowAge(),
                dog.isPublicShowPhoto(),
                dog.isPublicShowColor(),
                dog.isPublicShowFeatures(),
                dog.isPublicShowContact(),
                dog.isPublicProfile(),
                photo,
                dog.getCreatedAt(),
                dog.getUpdatedAt(),
                accessRole
        );
    }
}
