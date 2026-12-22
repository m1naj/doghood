package com.doghood.identity.domain;

import com.doghood.common.security.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private UserRole role;

    @Column(name = "blocked_at")
    private Instant blockedAt;

    @Column(name = "blocked_by")
    private UUID blockedBy;

    @Column(name = "block_reason", length = 500)
    private String blockReason;

    protected AppUser() {
    }

    public AppUser(UUID id, String email, String passwordHash, Instant createdAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.createdAt = createdAt;
        this.enabled = true;
        this.role = UserRole.USER;
        this.emailVerifiedAt = null;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public UserRole getRole() {
        return role;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public void verifyEmail(Instant now) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = now;
        }
    }

    public Instant getBlockedAt() {
        return blockedAt;
    }

    public UUID getBlockedBy() {
        return blockedBy;
    }

    public String getBlockReason() {
        return blockReason;
    }

    public boolean isBlocked() {
        return !enabled;
    }

    /** Blocks the account and records who/when/why; requires a 3..500 char reason. */
    public void block(UUID adminId, String reason, Instant at) {
        if (!enabled || adminId == null || at == null || reason == null) {
            throw new IllegalStateException("Only an active account can be blocked with a reason");
        }
        String trimmed = reason.trim();
        if (trimmed.length() < 3 || trimmed.length() > 500) {
            throw new IllegalArgumentException("Block reason must be 3..500 characters");
        }
        this.enabled = false;
        this.blockedAt = at;
        this.blockedBy = adminId;
        this.blockReason = trimmed;
    }

    public void unblock() {
        if (enabled) {
            throw new IllegalStateException("Only a blocked account can be unblocked");
        }
        this.enabled = true;
        this.blockedAt = null;
        this.blockedBy = null;
        this.blockReason = null;
    }

    public void changeRole(UserRole next) {
        if (next == null) {
            throw new IllegalArgumentException("Role is required");
        }
        this.role = next;
    }
}
