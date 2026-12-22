package com.doghood.lostpets.domain;

/**
 * Stored statuses are NEEDS_REVIEW, ACTIVE, CLOSED and REJECTED. EXPIRED is an
 * effective read-time status for an ACTIVE report whose expiresAt has passed.
 */
public enum LostPetReportStatus {
    NEEDS_REVIEW,
    ACTIVE,
    CLOSED,
    REJECTED,
    EXPIRED
}
