package com.doghood.identity.telegram.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One-time Telegram deep-link verification. Only the SHA-256 hash of the
 * deep-link token is stored; Telegram numeric ids are kept only to correlate
 * the /start command with the shared-contact message.
 */
@Entity
@Table(name = "telegram_phone_links")
public class TelegramPhoneLink {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, length = 64, updatable = false, unique = true)
    private String tokenHash;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private TelegramLinkStatus status;

    @Column(name = "telegram_user_id")
    private Long telegramUserId;

    @Column(name = "chat_id")
    private Long chatId;

    @Column(name = "failure_code", length = 32)
    private String failureCode;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    protected TelegramPhoneLink() {
    }

    public TelegramPhoneLink(
            UUID id,
            UUID userId,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt
    ) {
        this.id = id;
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.status = TelegramLinkStatus.PENDING;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public TelegramLinkStatus getStatus() {
        return status;
    }

    public Long getTelegramUserId() {
        return telegramUserId;
    }

    public Long getChatId() {
        return chatId;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public void bindTelegram(long telegramUserId, long chatId) {
        if (status != TelegramLinkStatus.PENDING) {
            throw new IllegalStateException("Only pending links can be bound to Telegram");
        }
        if (this.telegramUserId != null && this.telegramUserId != telegramUserId) {
            throw new IllegalStateException("Telegram link is already bound to another account");
        }
        this.telegramUserId = telegramUserId;
        this.chatId = chatId;
    }

    public void markConsumed(Instant at) {
        if (status != TelegramLinkStatus.PENDING || at == null) {
            throw new IllegalStateException("Only pending links can be consumed");
        }
        this.status = TelegramLinkStatus.CONSUMED;
        this.consumedAt = at;
    }

    public void markFailed(String failureCode, Instant at) {
        if (status != TelegramLinkStatus.PENDING || at == null || failureCode == null) {
            throw new IllegalStateException("Only pending links can fail");
        }
        this.status = TelegramLinkStatus.FAILED;
        this.failureCode = failureCode;
        this.consumedAt = at;
    }
}
