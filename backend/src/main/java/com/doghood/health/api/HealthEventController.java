package com.doghood.health.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.health.api.dto.HealthEventRequest;
import com.doghood.health.api.dto.HealthEventResponse;
import com.doghood.health.service.HealthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dogs/{dogId}/health-events")
public class HealthEventController {

    private final HealthService health;

    public HealthEventController(HealthService health) {
        this.health = health;
    }

    @PostMapping
    public ResponseEntity<HealthEventResponse> create(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID dogId,
            @Valid @RequestBody HealthEventRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(health.create(owner, dogId, request));
    }

    @GetMapping
    public List<HealthEventResponse> list(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID dogId
    ) {
        return health.list(owner, dogId);
    }

    @DeleteMapping("/{eventId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID dogId,
            @PathVariable UUID eventId
    ) {
        health.delete(owner, dogId, eventId);
        return ResponseEntity.noContent().build();
    }
}
