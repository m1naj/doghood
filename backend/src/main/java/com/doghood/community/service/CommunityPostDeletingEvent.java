package com.doghood.community.service;

/**
 * Published before a community post is deleted so other modules can schedule
 * cleanup of post-owned objects (photos, quarantined uploads) after commit.
 */
public record CommunityPostDeletingEvent(java.util.UUID postId) {
}
