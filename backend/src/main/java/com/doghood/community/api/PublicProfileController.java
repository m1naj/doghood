package com.doghood.community.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.dto.CommunityPostPageResponse;
import com.doghood.community.service.CommunityPostService;
import com.doghood.owner.api.dto.AuthorFollowResponse;
import com.doghood.owner.api.dto.AuthorListPageResponse;
import com.doghood.owner.api.dto.PublicAuthorProfileResponse;
import com.doghood.owner.service.AuthorDirectoryService;
import com.doghood.owner.service.AuthorDirectoryService.AuthorDirectoryEntry;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Public Instagram-like author profiles: profile header, published post grid
 * and follow/unfollow. Public GETs are allowlisted; follow writes require auth.
 */
@RestController
@RequestMapping("/api/v1/profiles")
public class PublicProfileController {

    private final AuthorDirectoryService authors;
    private final CommunityPostService posts;

    public PublicProfileController(AuthorDirectoryService authors, CommunityPostService posts) {
        this.authors = authors;
        this.posts = posts;
    }

    @GetMapping("/{username}")
    public PublicAuthorProfileResponse profile(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable String username
    ) {
        UUID viewerId = viewer == null ? null : viewer.userId();
        AuthorDirectoryEntry entry = authors.requireVisible(viewerId, username);
        long postsCount = posts.countPublishedByAuthor(entry.userId());
        return authors.getPublicProfile(viewerId, entry.username(), postsCount);
    }

    @GetMapping("/{username}/posts")
    public CommunityPostPageResponse posts(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable String username,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        UUID viewerId = viewer == null ? null : viewer.userId();
        AuthorDirectoryEntry entry = authors.requireVisible(viewerId, username);
        return posts.listPublishedByAuthor(viewerId, entry.userId(), limit, offset);
    }

    @GetMapping("/{username}/followers")
    public AuthorListPageResponse followers(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable String username,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return authors.listFollowers(
                viewer == null ? null : viewer.userId(), username, limit, offset);
    }

    @GetMapping("/{username}/following")
    public AuthorListPageResponse following(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable String username,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return authors.listFollowing(
                viewer == null ? null : viewer.userId(), username, limit, offset);
    }

    @PostMapping("/{username}/follow")
    public AuthorFollowResponse follow(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable String username
    ) {
        return authors.follow(viewer.userId(), username);
    }

    @DeleteMapping("/{username}/follow")
    public AuthorFollowResponse unfollow(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable String username
    ) {
        return authors.unfollow(viewer.userId(), username);
    }
}
