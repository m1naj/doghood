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

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "phone_e164", length = 20)
    private String phoneE164;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Column(name = "trusted_publisher", nullable = false)
    private boolean trustedPublisher;

    @Column(name = "trusted_source", length = 16)
    @Enumerated(EnumType.STRING)
    private TrustSource trustedSource;

    @Column(name = "trusted_at")
    private Instant trustedAt;

    @Column(name = "trusted_by")
    private UUID trustedBy;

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

    public void changePassword(String newPasswordHash) {
        if (newPasswordHash == null || newPasswordHash.isBlank()) {
            throw new IllegalArgumentException("Password hash is required");
        }
        this.passwordHash = newPasswordHash;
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
        grantTrustByPhoneEmail(now);
    }

    public String getPhoneE164() {
        return phoneE164;
    }

    public Instant getPhoneVerifiedAt() {
        return phoneVerifiedAt;
    }

    public boolean isPhoneVerified() {
        return phoneVerifiedAt != null && phoneE164 != null;
    }

    public boolean hasTrustedPublisherRole() {
        return role != null && role.canModerate();
    }

    /**
     * Effective trusted-publisher flag: explicit manual/phone trust OR
     * automatic trust for MODERATOR/ADMIN roles. The role trust is derived and
     * never persisted to trusted_publisher/trusted_source/trusted_at.
     */
    public boolean isTrustedPublisher() {
        return trustedPublisher || hasTrustedPublisherRole();
    }

    /** Raw persisted flag, used by admin grant/revoke bookkeeping. */
    public boolean hasExplicitTrust() {
        return trustedPublisher;
    }

    /** Effective source; role trust takes precedence while the role lasts. */
    public TrustSource getTrustedSource() {
        return hasTrustedPublisherRole() ? TrustSource.ROLE : trustedSource;
    }

    public Instant getTrustedAt() {
        return hasTrustedPublisherRole() ? null : trustedAt;
    }

    public UUID getTrustedBy() {
        return trustedBy;
    }

    public void verifyPhone(String phoneE164, Instant now) {
        if (phoneE164 == null || !phoneE164.matches("^\\+[1-9][0-9]{9,14}$") || now == null) {
            throw new IllegalArgumentException("A valid E.164 phone and time are required");
        }
        this.phoneE164 = phoneE164;
        this.phoneVerifiedAt = now;
        grantTrustByPhoneEmail(now);
    }

    /** Auto-grant when both email and phone are verified; an existing manual grant stays manual. */
    public void grantTrustByPhoneEmail(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Grant time is required");
        }
        if (this.trustedPublisher || !isEmailVerified() || !isPhoneVerified()) {
            return;
        }
        this.trustedPublisher = true;
        this.trustedSource = TrustSource.PHONE_EMAIL;
        this.trustedAt = now;
        this.trustedBy = null;
    }

    /** Manual admin grant works without a verified phone and records the admin. */
    public void grantTrustManually(UUID adminId, Instant now) {
        if (this.trustedPublisher) {
            throw new IllegalStateException("Account is already a trusted publisher");
        }
        if (adminId == null || now == null) {
            throw new IllegalArgumentException("Admin and grant time are required");
        }
        this.trustedPublisher = true;
        this.trustedSource = TrustSource.MANUAL;
        this.trustedAt = now;
        this.trustedBy = adminId;
    }

    /** Revokes the flag regardless of verified email/phone; verification data is kept. */
    public void revokeTrust() {
        if (!this.trustedPublisher) {
            throw new IllegalStateException("Account is not a trusted publisher");
        }
        this.trustedPublisher = false;
        this.trustedSource = null;
        this.trustedAt = null;
        this.trustedBy = null;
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

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /**
     * Replaces all personal account fields with non-personal tombstone values
     * while keeping the row id for referential integrity of anonymized audit data.
     */
    public void tombstone(String placeholderEmail, String newPasswordHash, Instant at) {
        if (deletedAt != null || placeholderEmail == null || newPasswordHash == null || at == null) {
            throw new IllegalStateException("Only an active account can be tombstoned");
        }
        if (!placeholderEmail.matches("^deleted\\+[0-9a-fA-F-]+@deleted\\.invalid$")) {
            throw new IllegalArgumentException("Placeholder email has an invalid format");
        }
        // Constraint app_users_block_state requires blocked fields when enabled=false.
        this.email = placeholderEmail;
        this.passwordHash = newPasswordHash;
        this.role = UserRole.USER;
        this.emailVerifiedAt = null;
        this.phoneE164 = null;
        this.phoneVerifiedAt = null;
        this.trustedPublisher = false;
        this.trustedSource = null;
        this.trustedAt = null;
        this.trustedBy = null;
        this.enabled = false;
        this.blockedAt = at;
        this.blockedBy = this.id;
        this.blockReason = "account_deleted";
        this.deletedAt = at;
    }
}
