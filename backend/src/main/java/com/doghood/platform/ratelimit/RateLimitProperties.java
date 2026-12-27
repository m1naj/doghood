package com.doghood.platform.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configurable fixed-window limits for abuse protection (P0-5). Identifiers are
 * HMAC-hashed with {@code pepper} before storage; raw IPs, emails and user ids
 * never enter the rate limit table or logs.
 */
@ConfigurationProperties(prefix = "doghood.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        String pepper,
        Rule registerIp,
        Rule registerEmail,
        Rule loginIp,
        Rule loginEmail,
        Rule resendIp,
        Rule resendEmail,
        Rule passwordResetIp,
        Rule passwordResetEmail,
        Rule verifyIp,
        Rule publicRead,
        Rule publicDogCard,
        Rule publicDogSearch,
        Rule communityPostUser,
        Rule communityCommentUser,
        Rule communityReactionUser,
        Rule lostPetUser,
        Rule placeSuggestionUser,
        Rule reviewUser,
        Rule placeCommentUser,
        Rule reportUser,
        Rule blockUser,
        Rule appealUser,
        Rule uploadUser,
        Rule householdInviteUser,
        Rule notificationSettingsUser,
        Rule phoneCodeUser,
        Rule phoneCodePhone,
        Rule followUser,
        Rule profileUpdateUser,
        Rule changePasswordUser
) {

    public record Rule(int limit, Duration window) {
    }

    public RateLimitProperties {
        if (pepper == null || pepper.isBlank()) {
            throw new IllegalArgumentException("doghood.rate-limit.pepper must not be blank");
        }
        registerIp = require(registerIp, "register-ip");
        registerEmail = require(registerEmail, "register-email");
        loginIp = require(loginIp, "login-ip");
        loginEmail = require(loginEmail, "login-email");
        resendIp = require(resendIp, "resend-ip");
        resendEmail = require(resendEmail, "resend-email");
        passwordResetIp = require(passwordResetIp, "password-reset-ip");
        passwordResetEmail = require(passwordResetEmail, "password-reset-email");
        verifyIp = require(verifyIp, "verify-ip");
        publicRead = require(publicRead, "public-read");
        publicDogCard = require(publicDogCard, "public-dog-card");
        publicDogSearch = require(publicDogSearch, "public-dog-search");
        communityPostUser = require(communityPostUser, "community-post-user");
        communityCommentUser = require(communityCommentUser, "community-comment-user");
        communityReactionUser = require(communityReactionUser, "community-reaction-user");
        lostPetUser = require(lostPetUser, "lost-pet-user");
        placeSuggestionUser = require(placeSuggestionUser, "place-suggestion-user");
        reviewUser = require(reviewUser, "review-user");
        placeCommentUser = require(placeCommentUser, "place-comment-user");
        reportUser = require(reportUser, "report-user");
        blockUser = require(blockUser, "block-user");
        appealUser = require(appealUser, "appeal-user");
        uploadUser = require(uploadUser, "upload-user");
        householdInviteUser = require(householdInviteUser, "household-invite-user");
        notificationSettingsUser = require(notificationSettingsUser, "notification-settings-user");
        phoneCodeUser = require(phoneCodeUser, "phone-code-user");
        phoneCodePhone = require(phoneCodePhone, "phone-code-phone");
        followUser = require(followUser, "follow-user");
        profileUpdateUser = require(profileUpdateUser, "profile-update-user");
        changePasswordUser = require(changePasswordUser, "change-password-user");
    }

    public Rule ruleFor(RateLimitRule rule) {
        return switch (rule) {
            case REGISTER_IP -> registerIp;
            case REGISTER_EMAIL -> registerEmail;
            case LOGIN_IP -> loginIp;
            case LOGIN_EMAIL -> loginEmail;
            case RESEND_IP -> resendIp;
            case RESEND_EMAIL -> resendEmail;
            case PASSWORD_RESET_IP -> passwordResetIp;
            case PASSWORD_RESET_EMAIL -> passwordResetEmail;
            case VERIFY_IP -> verifyIp;
            case PUBLIC_READ -> publicRead;
            case PUBLIC_DOG_CARD -> publicDogCard;
            case PUBLIC_DOG_SEARCH -> publicDogSearch;
            case COMMUNITY_POST_USER -> communityPostUser;
            case COMMUNITY_COMMENT_USER -> communityCommentUser;
            case COMMUNITY_REACTION_USER -> communityReactionUser;
            case LOST_PET_USER -> lostPetUser;
            case PLACE_SUGGESTION_USER -> placeSuggestionUser;
            case REVIEW_USER -> reviewUser;
            case PLACE_COMMENT_USER -> placeCommentUser;
            case REPORT_USER -> reportUser;
            case BLOCK_USER -> blockUser;
            case APPEAL_USER -> appealUser;
            case UPLOAD_USER -> uploadUser;
            case HOUSEHOLD_INVITE_USER -> householdInviteUser;
            case NOTIFICATION_SETTINGS_USER -> notificationSettingsUser;
            case PHONE_CODE_USER -> phoneCodeUser;
            case PHONE_CODE_PHONE -> phoneCodePhone;
            case FOLLOW_USER -> followUser;
            case CHANGE_PASSWORD_USER -> changePasswordUser;
            case PROFILE_UPDATE_USER -> profileUpdateUser;
        };
    }

    private static Rule require(Rule rule, String name) {
        if (rule == null) {
            throw new IllegalArgumentException("doghood.rate-limit." + name + " must be configured");
        }
        if (rule.limit() < 1 || rule.limit() > 100_000) {
            throw new IllegalArgumentException(
                    "doghood.rate-limit." + name + ".limit must be between 1 and 100000");
        }
        if (rule.window() == null || rule.window().isZero() || rule.window().isNegative()
                || rule.window().compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.rate-limit." + name + ".window must be positive and at most 7 days");
        }
        return rule;
    }
}
