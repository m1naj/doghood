package com.doghood.community.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.dto.CommunityPostPageResponse;
import com.doghood.community.api.dto.CommunityPostRequest;
import com.doghood.community.api.dto.CommunityPostResponse;
import com.doghood.community.service.CommunityPostService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/community/posts")
public class CommunityPostController {

    private final CommunityPostService posts;

    public CommunityPostController(CommunityPostService posts) {
        this.posts = posts;
    }

    @PostMapping
    public ResponseEntity<CommunityPostResponse> create(
            @AuthenticationPrincipal AuthenticatedUser author,
            @Valid @RequestBody CommunityPostRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(posts.create(author, request));
    }

    @GetMapping
    public CommunityPostPageResponse feed(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @RequestParam(required = false) String cityId,
            @RequestParam(required = false) String feed,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return posts.feed(viewer, cityId, feed, limit, offset);
    }

    @GetMapping("/mine")
    public List<CommunityPostResponse> mine(@AuthenticationPrincipal AuthenticatedUser author) {
        return posts.listMine(author);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID id
    ) {
        posts.delete(author, id);
        return ResponseEntity.noContent().build();
    }
}
