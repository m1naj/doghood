package com.doghood.community.service;

/** Published before a community comment is deleted to clean up its objects. */
public record CommunityCommentDeletingEvent(java.util.UUID commentId) {
}
