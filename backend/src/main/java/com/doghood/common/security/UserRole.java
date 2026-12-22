package com.doghood.common.security;

/**
 * Application-level role. Only moderators and admins may access the moderation
 * queue and decision endpoints; roles are assigned operationally, not via API.
 */
public enum UserRole {
    USER,
    MODERATOR,
    ADMIN;

    public boolean canModerate() {
        return this == MODERATOR || this == ADMIN;
    }
}
