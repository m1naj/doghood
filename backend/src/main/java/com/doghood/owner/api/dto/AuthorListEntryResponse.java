package com.doghood.owner.api.dto;

/**
 * One public profile row in a followers/following list. {@code following}
 * reflects whether the current viewer follows this row's author and
 * {@code self} marks the viewer's own account; no account id/email is exposed.
 */
public record AuthorListEntryResponse(
        AuthorSummaryResponse author,
        boolean following,
        boolean self
) {
}
