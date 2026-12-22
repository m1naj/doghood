package com.doghood.common.security;

import java.util.UUID;

/**
 * The only user identity exposed to controllers. Contains no token or secret.
 */
public record AuthenticatedUser(UUID userId, String email, UserRole role) {
}
