package com.doghood.health.service;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.health.api.dto.MedicalAlertRequest;
import com.doghood.health.api.dto.MedicalAlertResponse;
import com.doghood.health.api.exception.HealthEventValidationException;
import com.doghood.health.api.exception.MedicalAlertNotFoundException;
import com.doghood.health.domain.MedicalAlert;
import com.doghood.health.domain.MedicalAlertKind;
import com.doghood.health.domain.MedicalAlertSeverity;
import com.doghood.health.repo.MedicalAlertRepository;
import com.doghood.pets.service.DogAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class MedicalAlertService {

    private final MedicalAlertRepository alerts;
    private final DogAccessService dogs;

    public MedicalAlertService(MedicalAlertRepository alerts, DogAccessService dogs) {
        this.alerts = alerts;
        this.dogs = dogs;
    }

    @Transactional(readOnly = true)
    public List<MedicalAlertResponse> list(AuthenticatedUser user, UUID dogId) {
        dogs.requireReadAccess(user, dogId);
        return alerts.findAllByDogIdOrderByCreatedAtDescIdDesc(dogId).stream()
                .map(MedicalAlertService::toResponse)
                .toList();
    }

    @Transactional
    public MedicalAlertResponse create(
            AuthenticatedUser user,
            UUID dogId,
            MedicalAlertRequest request
    ) {
        dogs.requireWriteAccess(user, dogId);
        MedicalAlertKind kind = parseKind(request.kind());
        MedicalAlertSeverity severity = parseSeverity(request.severity());
        String title = requiredTitle(request.title());
        String details = normalizeDetails(request.details());
        MedicalAlert alert = new MedicalAlert(
                UUID.randomUUID(),
                dogId,
                kind,
                title,
                details,
                severity,
                user.userId(),
                Instant.now()
        );
        alerts.saveAndFlush(alert);
        return toResponse(alert);
    }

    @Transactional
    public void delete(AuthenticatedUser user, UUID dogId, UUID alertId) {
        dogs.requireWriteAccess(user, dogId);
        MedicalAlert alert = alerts.findByIdAndDogId(alertId, dogId)
                .orElseThrow(MedicalAlertNotFoundException::new);
        alerts.delete(alert);
    }

    private static MedicalAlertKind parseKind(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new HealthEventValidationException();
        }
        try {
            return MedicalAlertKind.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new HealthEventValidationException();
        }
    }

    private static MedicalAlertSeverity parseSeverity(String raw) {
        if (raw == null || raw.isBlank()) {
            return MedicalAlertSeverity.UNKNOWN;
        }
        try {
            return MedicalAlertSeverity.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new HealthEventValidationException();
        }
    }

    private static String requiredTitle(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() < 2 || value.length() > 160) {
            throw new HealthEventValidationException();
        }
        return value;
    }

    private static String normalizeDetails(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > 1000) {
            throw new HealthEventValidationException();
        }
        return value;
    }

    private static MedicalAlertResponse toResponse(MedicalAlert alert) {
        return new MedicalAlertResponse(
                alert.getId(),
                alert.getDogId(),
                alert.getKind().name(),
                alert.getTitle(),
                alert.getDetails(),
                alert.getSeverity().name(),
                alert.getCreatedAt()
        );
    }
}
