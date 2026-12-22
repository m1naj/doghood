package com.doghood.places.domain;

public enum PlaceVerificationStatus {
    USER_SUBMITTED,
    BUSINESS_CLAIMED,
    MODERATOR_VERIFIED,
    NEEDS_REVIEW,
    REJECTED;

    /**
     * Only reviewed/published cards are readable through the places API.
     * NEEDS_REVIEW and REJECTED cards are hidden behind the same 404 as missing ones.
     */
    public boolean isPubliclyVisible() {
        return this == USER_SUBMITTED || this == BUSINESS_CLAIMED || this == MODERATOR_VERIFIED;
    }
}
