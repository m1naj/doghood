package com.doghood.pets.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.pets.api.dto.DogPassportRequest;
import com.doghood.pets.api.dto.DogProfileRequest;
import com.doghood.pets.api.dto.DogResponse;
import com.doghood.pets.api.dto.DogVisibilityRequest;
import com.doghood.pets.api.dto.PublicDogPageResponse;
import com.doghood.pets.api.dto.PublicDogResponse;
import com.doghood.pets.service.DogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class DogController {

    private final DogService dogs;

    public DogController(DogService dogs) {
        this.dogs = dogs;
    }

    @PostMapping("/dogs")
    public ResponseEntity<DogResponse> create(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @Valid @RequestBody DogProfileRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dogs.create(owner, request));
    }

    @GetMapping("/dogs")
    public List<DogResponse> list(@AuthenticationPrincipal AuthenticatedUser owner) {
        return dogs.listForOwner(owner);
    }

    @GetMapping("/dogs/{id}")
    public DogResponse get(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        return dogs.getForOwner(owner, id);
    }

    @PutMapping("/dogs/{id}")
    public DogResponse update(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id,
            @Valid @RequestBody DogProfileRequest request
    ) {
        return dogs.updateForOwner(owner, id, request);
    }

    @PatchMapping("/dogs/{id}/visibility")
    public DogResponse updateVisibility(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id,
            @Valid @RequestBody DogVisibilityRequest request
    ) {
        return dogs.updateVisibility(owner, id, request);
    }

    @PatchMapping("/dogs/{id}/passport")
    public DogResponse updatePassport(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id,
            @Valid @RequestBody DogPassportRequest request
    ) {
        return dogs.updatePassport(owner, id, request);
    }

    @PutMapping(
            value = "/dogs/{id}/photo",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public DogResponse uploadPhoto(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file
    ) {
        return dogs.uploadPhoto(owner, id, file);
    }

    @DeleteMapping("/dogs/{id}/photo")
    public ResponseEntity<Void> removePhoto(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        dogs.removePhoto(owner, id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/dogs/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        dogs.deleteForOwner(owner, id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Public opt-in directory for any visitor. Guests must pass {@code cityId};
     * authenticated callers fall back to their completed profile city.
     */
    @GetMapping("/public/dogs")
    public PublicDogPageResponse searchPublicProfiles(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @RequestParam(required = false) String cityId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sex,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return dogs.searchPublicProfiles(viewer, cityId, q, sex, limit, offset);
    }

    /**
     * Public opt-in card for any visitor (including anonymous guests). The dog's
     * owner must have enabled {@code publicProfile}; otherwise the response is
     * the same 404 as for a missing dog.
     */
    @GetMapping("/public/dogs/{id}")
    public PublicDogResponse publicProfile(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable UUID id
    ) {
        return dogs.getPublicProfile(viewer, id);
    }
}
