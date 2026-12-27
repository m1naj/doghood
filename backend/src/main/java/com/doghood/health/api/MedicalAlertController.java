package com.doghood.health.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.health.api.dto.MedicalAlertRequest;
import com.doghood.health.api.dto.MedicalAlertResponse;
import com.doghood.health.service.MedicalAlertService;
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
@RequestMapping("/api/v1/dogs/{dogId}/medical-alerts")
public class MedicalAlertController {

    private final MedicalAlertService alerts;

    public MedicalAlertController(MedicalAlertService alerts) {
        this.alerts = alerts;
    }

    @PostMapping
    public ResponseEntity<MedicalAlertResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID dogId,
            @Valid @RequestBody MedicalAlertRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(alerts.create(user, dogId, request));
    }

    @GetMapping
    public List<MedicalAlertResponse> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID dogId
    ) {
        return alerts.list(user, dogId);
    }

    @DeleteMapping("/{alertId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID dogId,
            @PathVariable UUID alertId
    ) {
        alerts.delete(user, dogId, alertId);
        return ResponseEntity.noContent().build();
    }
}
