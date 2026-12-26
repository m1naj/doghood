package com.doghood.identity.domain;

public enum TrustSource {
    MANUAL,
    PHONE_EMAIL,
    /**
     * Effective source for MODERATOR/ADMIN roles: trusted automatically because
     * of the role. Never stored in app_users.trusted_source (derived at read).
     */
    ROLE
}
