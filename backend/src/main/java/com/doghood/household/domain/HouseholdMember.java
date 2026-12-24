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
@Table(name = "household_members")
public class HouseholdMember {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "member_user_id", nullable = false, updatable = false)
    private UUID memberUserId;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private HouseholdRole role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HouseholdMember() {
    }

    public HouseholdMember(
            UUID id,
            UUID ownerId,
            UUID memberUserId,
            HouseholdRole role,
            Instant now
    ) {
        if (!role.isAssignable()) {
            throw new IllegalArgumentException("Only FAMILY_ADMIN or MEMBER can be a household member");
        }
        this.id = id;
        this.ownerId = ownerId;
        this.memberUserId = memberUserId;
        this.role = role;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void changeRole(HouseholdRole next, Instant now) {
        if (!next.isAssignable()) {
            throw new IllegalArgumentException("Only FAMILY_ADMIN or MEMBER can be a household member");
        }
        this.role = next;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getMemberUserId() {
        return memberUserId;
    }

    public HouseholdRole getRole() {
        return role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
