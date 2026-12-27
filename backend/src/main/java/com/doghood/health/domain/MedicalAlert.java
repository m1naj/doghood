package com.doghood.health.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dog_medical_alerts")
public class MedicalAlert {

    @Id
    private UUID id;

    @Column(name = "dog_id", nullable = false, updatable = false)
    private UUID dogId;

    @Column(nullable = false, length = 24, updatable = false)
    @Enumerated(EnumType.STRING)
    private MedicalAlertKind kind;

    @Column(nullable = false, length = 160, updatable = false)
    private String title;

    @Column(length = 1000, updatable = false)
    private String details;

    @Column(nullable = false, length = 16, updatable = false)
    @Enumerated(EnumType.STRING)
    private MedicalAlertSeverity severity;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MedicalAlert() {
    }

    public MedicalAlert(
            UUID id,
            UUID dogId,
            MedicalAlertKind kind,
            String title,
            String details,
            MedicalAlertSeverity severity,
            UUID createdBy,
            Instant createdAt
    ) {
        this.id = id;
        this.dogId = dogId;
        this.kind = kind;
        this.title = title;
        this.details = details;
        this.severity = severity;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDogId() {
        return dogId;
    }

    public MedicalAlertKind getKind() {
        return kind;
    }

    public String getTitle() {
        return title;
    }

    public String getDetails() {
        return details;
    }

    public MedicalAlertSeverity getSeverity() {
        return severity;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
