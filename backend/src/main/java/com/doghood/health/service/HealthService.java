package com.doghood.health.service;

import com.doghood.attachments.api.dto.AttachmentResponse;
import com.doghood.attachments.api.exception.AttachmentAlreadyUsedException;
import com.doghood.attachments.service.AttachmentService;
import com.doghood.attachments.service.AttachmentService.AttachmentDetails;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.health.api.dto.HealthEventRequest;
import com.doghood.health.api.dto.HealthEventResponse;
import com.doghood.health.api.exception.HealthEventNotFoundException;
import com.doghood.health.api.exception.HealthEventValidationException;
import com.doghood.health.domain.HealthEvent;
import com.doghood.health.domain.HealthEventType;
import com.doghood.health.repo.HealthEventRepository;
import com.doghood.pets.service.DogAccessService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class HealthService {

    private final HealthEventRepository events;
    private final DogAccessService dogs;
    private final AttachmentService attachments;

    public HealthService(
            HealthEventRepository events,
            DogAccessService dogs,
            AttachmentService attachments
    ) {
        this.events = events;
        this.dogs = dogs;
        this.attachments = attachments;
    }

    @Transactional
    public HealthEventResponse create(
            AuthenticatedUser owner,
            UUID dogId,
            HealthEventRequest request
    ) {
        dogs.requireWriteAccess(owner, dogId);

        HealthEventType type = typeFrom(request.type());
        Integer weightGrams = weightGramsFor(type, request.weightKg());
        String notes = normalizeOptional(request.notes());

        String clinicName = normalizeOptional(request.clinicName());
        String vetName = normalizeOptional(request.vetName());
        String visitReason = normalizeOptional(request.visitReason());
        String recommendations = normalizeOptional(request.recommendations());
        String vaccineName = normalizeOptional(request.vaccineName());
        validateTypeSpecificFields(
                type,
                request.eventDate(),
                clinicName,
                vetName,
                visitReason,
                recommendations,
                request.costRub(),
                vaccineName,
                request.nextDueDate()
        );
        BigDecimal costRub = request.costRub() == null
                ? null
                : request.costRub().setScale(2, RoundingMode.HALF_UP);

        AttachmentDetails attachment = null;
        if (request.attachmentId() != null) {
            attachment = attachments.requireOwnedHealthAttachment(owner, dogId, request.attachmentId());
            if (events.existsByAttachmentId(request.attachmentId())) {
                throw new AttachmentAlreadyUsedException();
            }
        }

        HealthEvent event = new HealthEvent(
                UUID.randomUUID(),
                dogId,
                type,
                request.eventDate(),
                notes,
                weightGrams,
                clinicName,
                vetName,
                visitReason,
                recommendations,
                costRub,
                vaccineName,
                request.nextDueDate(),
                attachment == null ? null : attachment.id(),
                owner.userId(),
                Instant.now()
        );
        events.saveAndFlush(event);
        return toResponse(event, attachment);
    }

    @Transactional(readOnly = true)
    public List<HealthEventResponse> list(AuthenticatedUser owner, UUID dogId) {
        dogs.requireReadAccess(owner, dogId);

        List<HealthEvent> owned = events.findAllByDogIdOrderByEventDateDescCreatedAtDesc(dogId);
        Set<UUID> attachmentIds = owned.stream()
                .map(HealthEvent::getAttachmentId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, AttachmentDetails> attachmentById =
                attachments.findAccessibleHealthAttachments(owner, dogId, attachmentIds);

        return owned.stream()
                .map(event -> toResponse(
                        event,
                        event.getAttachmentId() == null
                                ? null
                                : attachmentById.get(event.getAttachmentId())
                ))
                .toList();
    }

    @Transactional
    public void delete(AuthenticatedUser owner, UUID dogId, UUID eventId) {
        dogs.requireWriteAccess(owner, dogId);

        HealthEvent event = events.findByIdAndDogId(eventId, dogId)
                .orElseThrow(HealthEventNotFoundException::new);
        UUID attachmentId = event.getAttachmentId();

        events.delete(event);
        events.flush();

        if (attachmentId != null) {
            attachments.deleteUnlinked(attachmentId);
        }
    }

    private HealthEventType typeFrom(String value) {
        try {
            return HealthEventType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new HealthEventValidationException();
        }
    }

    private Integer weightGramsFor(HealthEventType type, BigDecimal weightKg) {
        if (type == HealthEventType.WEIGHT) {
            if (weightKg == null) {
                throw new HealthEventValidationException();
            }
            return weightKg.movePointRight(3).intValueExact();
        }
        if (weightKg != null) {
            throw new HealthEventValidationException();
        }
        return null;
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private void validateTypeSpecificFields(
            HealthEventType type,
            java.time.LocalDate eventDate,
            String clinicName,
            String vetName,
            String visitReason,
            String recommendations,
            BigDecimal costRub,
            String vaccineName,
            java.time.LocalDate nextDueDate
    ) {
        boolean hasVisitFields = clinicName != null || vetName != null || visitReason != null
                || recommendations != null || costRub != null;
        if (hasVisitFields && type != HealthEventType.VISIT) {
            throw new HealthEventValidationException();
        }
        boolean hasVaccineFields = vaccineName != null || nextDueDate != null;
        if (hasVaccineFields && type != HealthEventType.VACCINATION) {
            throw new HealthEventValidationException();
        }
        if (nextDueDate != null && nextDueDate.isBefore(eventDate)) {
            throw new HealthEventValidationException();
        }
        if (costRub != null && costRub.signum() < 0) {
            throw new HealthEventValidationException();
        }
    }

    private HealthEventResponse toResponse(HealthEvent event, AttachmentDetails attachment) {
        AttachmentResponse attachmentResponse =
                attachment == null ? null : attachments.toResponse(attachment);
        BigDecimal weightKg = null;
        if (event.getWeightGrams() != null) {
            weightKg = BigDecimal.valueOf(event.getWeightGrams(), 3).stripTrailingZeros();
            if (weightKg.scale() < 0) {
                weightKg = weightKg.setScale(0);
            }
        }

        return new HealthEventResponse(
                event.getId(),
                event.getDogId(),
                event.getEventType().name(),
                event.getEventDate(),
                event.getNotes(),
                weightKg,
                event.getClinicName(),
                event.getVetName(),
                event.getVisitReason(),
                event.getRecommendations(),
                event.getCostRub(),
                event.getVaccineName(),
                event.getNextDueDate(),
                attachmentResponse,
                event.getCreatedAt()
        );
    }
}
