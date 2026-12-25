package com.doghood.owner.api.dto;

/**
 * Public profile view: signed avatar, public bio and aggregate counters only.
 * No account UUID, email, phone, city, role or trust source is exposed.
 */
public record PublicAuthorProfileResponse(
        String username,
        String displayName,
        String bio,
        boolean trustedPublisher,
        ProfileAvatarResponse avatar,
        long postsCount,
        long followersCount,
        long followingCount,
        boolean following,
        boolean self
) {
}
