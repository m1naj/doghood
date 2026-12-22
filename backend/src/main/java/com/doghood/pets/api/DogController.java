package com.doghood.pets.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.pets.api.dto.DogProfileRequest;
import com.doghood.pets.api.dto.DogResponse;
import com.doghood.pets.service.DogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dogs")
public class DogController {

    private final DogService dogs;

    public DogController(DogService dogs) {
        this.dogs = dogs;
    }

    @PostMapping
    public ResponseEntity<DogResponse> create(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @Valid @RequestBody DogProfileRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dogs.create(owner, request));
    }

    @GetMapping
    public List<DogResponse> list(@AuthenticationPrincipal AuthenticatedUser owner) {
        return dogs.listForOwner(owner);
    }

    @GetMapping("/{id}")
    public DogResponse get(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        return dogs.getForOwner(owner, id);
    }

    @PutMapping("/{id}")
    public DogResponse update(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id,
            @Valid @RequestBody DogProfileRequest request
    ) {
        return dogs.updateForOwner(owner, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        dogs.deleteForOwner(owner, id);
        return ResponseEntity.noContent().build();
    }
}
