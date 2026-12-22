package com.doghood.community.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "community_posts")
public class CommunityPost {

    @Id
    private UUID id;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "city_id", nullable = false, updatable = false)
    private UUID cityId;

    @Column(nullable = false, length = 2000)
    private String body;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private CommunityPostStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "moderated_by")
    private UUID moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    protected CommunityPost() {
    }

    public CommunityPost(UUID id, UUID authorId, UUID cityId, String body, Instant now) {
        this.id = id;
        this.authorId = authorId;
        this.cityId = cityId;
        this.body = body;
        this.status = CommunityPostStatus.NEEDS_REVIEW;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getCityId() {
        return cityId;
    }

    public String getBody() {
        return body;
    }

    public CommunityPostStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public void publish(UUID moderatorId, Instant at) {
        if (status != CommunityPostStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only posts awaiting moderation can be published");
        }
        this.status = CommunityPostStatus.PUBLISHED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.publishedAt = at;
        this.updatedAt = at;
    }

    public void reject(UUID moderatorId, Instant at) {
        if (status != CommunityPostStatus.NEEDS_REVIEW || moderatorId == null || at == null) {
            throw new IllegalStateException("Only posts awaiting moderation can be rejected");
        }
        this.status = CommunityPostStatus.REJECTED;
        this.moderatedBy = moderatorId;
        this.moderatedAt = at;
        this.updatedAt = at;
    }
}
