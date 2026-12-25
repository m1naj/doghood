package com.doghood.placecomments.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.placecomments.api.dto.PlaceCommentPageResponse;
import com.doghood.placecomments.api.dto.PlaceCommentRequest;
import com.doghood.placecomments.api.dto.PlaceCommentResponse;
import com.doghood.placecomments.service.PlaceCommentService;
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
@RequestMapping("/api/v1/places")
public class PlaceCommentController {

    private final PlaceCommentService comments;

    public PlaceCommentController(PlaceCommentService comments) {
        this.comments = comments;
    }

    @GetMapping("/{placeId}/comments")
    public PlaceCommentPageResponse list(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable UUID placeId,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return comments.listPublished(
                viewer == null ? null : viewer.userId(), placeId, limit, offset);
    }

    @PostMapping("/{placeId}/comments")
    public ResponseEntity<PlaceCommentResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID placeId,
            @Valid @RequestBody PlaceCommentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comments.create(user.userId(), placeId, request));
    }

    @GetMapping("/{placeId}/comments/mine")
    public List<PlaceCommentResponse> mine(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID placeId
    ) {
        return comments.listMine(user.userId(), placeId);
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID commentId
    ) {
        comments.delete(user.userId(), commentId);
        return ResponseEntity.noContent().build();
    }
}
