package com.doghood.common.moderation;

/**
 * Controlled vocabulary for rejecting a publication. Stored by code and
 * rendered in Russian labels on the client.
 */
public enum ModerationRejectionReason {
    SPAM,
    OFF_TOPIC,
    INACCURATE,
    PERSONAL_DATA,
    OFFENSIVE,
    DUPLICATE,
    OTHER;

    public static boolean isAllowed(String raw) {
        if (raw == null) {
            return false;
        }
        for (ModerationRejectionReason value : values()) {
            if (value.name().equals(raw)) {
                return true;
            }
        }
        return false;
    }
}
