package com.doghood.places.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "place_suggestions")
public class PlaceSuggestion {

    @Id
    private UUID id;

    @Column(name = "place_id", nullable = false, unique = true, updatable = false)
    private UUID placeId;

    @Column(name = "suggested_by", nullable = false, updatable = false)
    private UUID suggestedBy;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private PlaceSuggestionStatus status;

    @Column(name = "moderated_by")
    private UUID moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlaceSuggestion() {
    }

    public PlaceSuggestion(UUID id, UUID placeId, UUID suggestedBy, Instant createdAt) {
        this.id = id;
        this.placeId = placeId;
        this.suggestedBy = suggestedBy;
        this.status = PlaceSuggestionStatus.PENDING;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPlaceId() {
        return placeId;
    }

    public UUID getSuggestedBy() {
        return suggestedBy;
    }

    public PlaceSuggestionStatus getStatus() {
        return status;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void approve(UUID moderatorId, Instant at) {
        decide(PlaceSuggestionStatus.APPROVED, moderatorId, at);
    }

    public void reject(UUID moderatorId, Instant at) {
        decide(PlaceSuggestionStatus.REJECTED, moderatorId, at);
    }

    private void decide(PlaceSuggestionStatus next, UUID moderatorId, Instant at) {
        if (status != PlaceSuggestionStatus.PENDING || moderatorId == null || at == null) {
            throw new IllegalStateException("Only pending suggestions can be moderated");
        }
        this.status = next;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.updatedAt = at;
    }
}
