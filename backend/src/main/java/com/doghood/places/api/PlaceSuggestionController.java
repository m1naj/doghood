package com.doghood.places.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.places.api.dto.PlaceSuggestionRequest;
import com.doghood.places.api.dto.PlaceSuggestionResponse;
import com.doghood.places.service.PlaceSuggestionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/places/suggestions")
public class PlaceSuggestionController {

    private final PlaceSuggestionService suggestions;

    public PlaceSuggestionController(PlaceSuggestionService suggestions) {
        this.suggestions = suggestions;
    }

    @PostMapping
    public ResponseEntity<PlaceSuggestionResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PlaceSuggestionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(suggestions.create(user.userId(), request));
    }

    @GetMapping
    public List<PlaceSuggestionResponse> mine(@AuthenticationPrincipal AuthenticatedUser user) {
        return suggestions.listMine(user.userId());
    }
}
