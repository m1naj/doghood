package com.doghood.owner.api.dto;

public record AuthorFollowResponse(
        boolean following,
        long followersCount,
        long followingCount
) {
}
