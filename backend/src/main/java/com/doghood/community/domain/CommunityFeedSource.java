package com.doghood.community.domain;

/**
 * Why a post appears in a feed. PROMOTED is reserved for the future
 * advertising/sponsored feed source; no promoted items are produced yet.
 */
public enum CommunityFeedSource {
    FOLLOWING,
    CITY_RECOMMENDED,
    CITY,
    PROMOTED
}
