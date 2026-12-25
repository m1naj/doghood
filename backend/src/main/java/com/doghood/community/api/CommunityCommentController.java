package com.doghood.community.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.dto.CommunityCommentPageResponse;
import com.doghood.community.api.dto.CommunityCommentRequest;
import com.doghood.community.api.dto.CommunityCommentResponse;
import com.doghood.community.service.CommunityCommentService;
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
@RequestMapping("/api/v1/community")
public class CommunityCommentController {

    private final CommunityCommentService comments;

    public CommunityCommentController(CommunityCommentService comments) {
        this.comments = comments;
    }

    @GetMapping("/posts/{postId}/comments")
    public CommunityCommentPageResponse list(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable UUID postId,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return comments.list(viewer, postId, limit, offset);
    }

    @PostMapping("/posts/{postId}/comments")
    public ResponseEntity<CommunityCommentResponse> create(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID postId,
            @Valid @RequestBody CommunityCommentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comments.create(author, postId, request));
    }

    @GetMapping("/comments/mine")
    public List<CommunityCommentResponse> mine(@AuthenticationPrincipal AuthenticatedUser author) {
        return comments.listMine(author);
    }

    @DeleteMapping("/comments/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID id
    ) {
        comments.delete(author, id);
        return ResponseEntity.noContent().build();
    }
}
