package com.doghood.platform.ratelimit;

public enum RateLimitRule {
    REGISTER_IP("register-ip"),
    REGISTER_EMAIL("register-email"),
    LOGIN_IP("login-ip"),
    LOGIN_EMAIL("login-email"),
    RESEND_IP("resend-ip"),
    RESEND_EMAIL("resend-email"),
    PASSWORD_RESET_IP("password-reset-ip"),
    PASSWORD_RESET_EMAIL("password-reset-email"),
    VERIFY_IP("verify-ip"),
    PUBLIC_READ("public-read"),
    PUBLIC_DOG_CARD("public-dog-card"),
    PUBLIC_DOG_SEARCH("public-dog-search"),
    COMMUNITY_POST_USER("community-post-user"),
    COMMUNITY_COMMENT_USER("community-comment-user"),
    COMMUNITY_REACTION_USER("community-reaction-user"),
    LOST_PET_USER("lost-pet-user"),
    PLACE_SUGGESTION_USER("place-suggestion-user"),
    REVIEW_USER("review-user"),
    PLACE_COMMENT_USER("place-comment-user"),
    REPORT_USER("report-user"),
    BLOCK_USER("block-user"),
    APPEAL_USER("appeal-user"),
    UPLOAD_USER("upload-user"),
    HOUSEHOLD_INVITE_USER("household-invite-user"),
    NOTIFICATION_SETTINGS_USER("notification-settings-user"),
    PHONE_CODE_USER("phone-code-user"),
    PHONE_CODE_PHONE("phone-code-phone"),
    FOLLOW_USER("follow-user"),
    CHANGE_PASSWORD_USER("change-password-user"),
    PROFILE_UPDATE_USER("profile-update-user");

    private final String key;

    RateLimitRule(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
