package com.doghood.household.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "household_invitations")
public class HouseholdInvitation {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "invitee_email", nullable = false, updatable = false, length = 320)
    private String inviteeEmail;

    @Column(nullable = false, updatable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private HouseholdRole role;

    @Column(name = "token_hash", nullable = false, updatable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private HouseholdInvitationStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    protected HouseholdInvitation() {
    }

    public HouseholdInvitation(
            UUID id,
            UUID ownerId,
            String inviteeEmail,
            HouseholdRole role,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt
    ) {
        if (!role.isAssignable()) {
            throw new IllegalArgumentException("Only FAMILY_ADMIN or MEMBER can be invited");
        }
        this.id = id;
        this.ownerId = ownerId;
        this.inviteeEmail = inviteeEmail;
        this.role = role;
        this.tokenHash = tokenHash;
        this.status = HouseholdInvitationStatus.PENDING;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public boolean isPendingAndActive(Instant now) {
        return status == HouseholdInvitationStatus.PENDING && expiresAt.isAfter(now);
    }

    public boolean isPendingExpired(Instant now) {
        return status == HouseholdInvitationStatus.PENDING && !expiresAt.isAfter(now);
    }

    public void accept(Instant now) {
        transition(HouseholdInvitationStatus.ACCEPTED, now);
    }

    public void decline(Instant now) {
        transition(HouseholdInvitationStatus.DECLINED, now);
    }

    public void revoke(Instant now) {
        transition(HouseholdInvitationStatus.REVOKED, now);
    }

    public void expire(Instant now) {
        if (status != HouseholdInvitationStatus.PENDING) {
            return;
        }
        this.status = HouseholdInvitationStatus.EXPIRED;
        this.respondedAt = now;
    }

    private void transition(HouseholdInvitationStatus next, Instant now) {
        if (status != HouseholdInvitationStatus.PENDING) {
            throw new IllegalStateException("Invitation is not pending");
        }
        this.status = next;
        this.respondedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getInviteeEmail() {
        return inviteeEmail;
    }

    public HouseholdRole getRole() {
        return role;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public HouseholdInvitationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }
}
