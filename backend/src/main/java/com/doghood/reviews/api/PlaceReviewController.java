package com.doghood.reviews.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.reviews.api.dto.PlaceReviewPageResponse;
import com.doghood.reviews.api.dto.PlaceReviewRequest;
import com.doghood.reviews.api.dto.PlaceReviewResponse;
import com.doghood.reviews.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/places/{placeId}/reviews")
public class PlaceReviewController {

    private final ReviewService reviews;

    public PlaceReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping
    public ResponseEntity<PlaceReviewResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID placeId,
            @Valid @RequestBody PlaceReviewRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reviews.create(user.userId(), placeId, request));
    }

    @GetMapping
    public PlaceReviewPageResponse list(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable UUID placeId,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return reviews.listPublished(
                viewer == null ? null : viewer.userId(), placeId, limit, offset);
    }

    @GetMapping("/me")
    public PlaceReviewResponse mine(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID placeId
    ) {
        return reviews.getMine(user.userId(), placeId);
    }
}
