package com.doghood.health.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "health_events")
public class HealthEvent {

    @Id
    private UUID id;

    @Column(name = "dog_id", nullable = false, updatable = false)
    private UUID dogId;

    @Column(name = "event_type", nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private HealthEventType eventType;

    @Column(name = "event_date", nullable = false, updatable = false)
    private LocalDate eventDate;

    @Column(length = 2000, updatable = false)
    private String notes;

    @Column(name = "weight_grams", updatable = false)
    private Integer weightGrams;

    @Column(name = "clinic_name", length = 160, updatable = false)
    private String clinicName;

    @Column(name = "vet_name", length = 160, updatable = false)
    private String vetName;

    @Column(name = "visit_reason", length = 300, updatable = false)
    private String visitReason;

    @Column(length = 2000, updatable = false)
    private String recommendations;

    @Column(name = "cost_rub", precision = 10, scale = 2, updatable = false)
    private java.math.BigDecimal costRub;

    @Column(name = "vaccine_name", length = 160, updatable = false)
    private String vaccineName;

    @Column(name = "next_due_date", updatable = false)
    private LocalDate nextDueDate;

    @Column(name = "attachment_id", updatable = false)
    private UUID attachmentId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected HealthEvent() {
    }

    public HealthEvent(
            UUID id,
            UUID dogId,
            HealthEventType eventType,
            LocalDate eventDate,
            String notes,
            Integer weightGrams,
            String clinicName,
            String vetName,
            String visitReason,
            String recommendations,
            java.math.BigDecimal costRub,
            String vaccineName,
            LocalDate nextDueDate,
            UUID attachmentId,
            UUID createdBy,
            Instant createdAt
    ) {
        this.id = id;
        this.dogId = dogId;
        this.eventType = eventType;
        this.eventDate = eventDate;
        this.notes = notes;
        this.weightGrams = weightGrams;
        this.clinicName = clinicName;
        this.vetName = vetName;
        this.visitReason = visitReason;
        this.recommendations = recommendations;
        this.costRub = costRub;
        this.vaccineName = vaccineName;
        this.nextDueDate = nextDueDate;
        this.attachmentId = attachmentId;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDogId() {
        return dogId;
    }

    public HealthEventType getEventType() {
        return eventType;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public String getNotes() {
        return notes;
    }

    public Integer getWeightGrams() {
        return weightGrams;
    }

    public String getClinicName() {
        return clinicName;
    }

    public String getVetName() {
        return vetName;
    }

    public String getVisitReason() {
        return visitReason;
    }

    public String getRecommendations() {
        return recommendations;
    }

    public java.math.BigDecimal getCostRub() {
        return costRub;
    }

    public String getVaccineName() {
        return vaccineName;
    }

    public LocalDate getNextDueDate() {
        return nextDueDate;
    }

    public UUID getAttachmentId() {
        return attachmentId;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
