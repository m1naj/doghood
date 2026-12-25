package com.doghood.owner.domain;

import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.City;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "owner_profiles")
public class OwnerProfile {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id")
    private City city;

    @Column(nullable = false, length = 8)
    private String locale;

    @Column(name = "onboarding_completed_at")
    private Instant onboardingCompletedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(nullable = false, length = 30)
    private String username;

    @Column(name = "display_name", length = 80)
    private String displayName;

    @Column(length = 300)
    private String bio;

    @Column(name = "profile_updated_at")
    private Instant profileUpdatedAt;

    protected OwnerProfile() {
    }

    public OwnerProfile(UUID id, AppUser user, String locale, Instant createdAt, String username) {
        this.id = id;
        this.user = user;
        this.locale = locale;
        this.createdAt = createdAt;
        this.username = username;
    }

    public UUID getId() {
        return id;
    }

    public AppUser getUser() {
        return user;
    }

    public City getCity() {
        return city;
    }

    public String getLocale() {
        return locale;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBio() {
        return bio;
    }

    public Instant getProfileUpdatedAt() {
        return profileUpdatedAt;
    }

    public void updatePublicProfile(String username, String displayName, String bio, Instant now) {
        this.username = username;
        this.displayName = displayName;
        this.bio = bio;
        this.profileUpdatedAt = now;
    }

    public boolean isOnboardingCompleted() {
        return onboardingCompletedAt != null;
    }

    public void complete(City city, String locale, Instant now) {
        this.city = city;
        this.locale = locale;
        this.onboardingCompletedAt = now;
    }

    /** Changes the owner's city without altering locale or onboarding state. */
    public void changeCity(City city) {
        this.city = city;
    }
}
