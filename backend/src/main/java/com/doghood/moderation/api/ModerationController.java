package com.doghood.moderation.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.moderation.api.dto.ModerationDecisionResponse;
import com.doghood.moderation.api.dto.ModerationQueueResponse;
import com.doghood.moderation.service.ModerationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/moderation")
public class ModerationController {

    private final ModerationService moderation;

    public ModerationController(ModerationService moderation) {
        this.moderation = moderation;
    }

    @GetMapping("/queue")
    public ModerationQueueResponse queue(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return moderation.queue(type, limit, offset);
    }

    @PostMapping("/place-suggestions/{id}/approve")
    public ModerationDecisionResponse approvePlaceSuggestion(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.approvePlaceSuggestion(id, moderator.userId());
    }

    @PostMapping("/place-suggestions/{id}/reject")
    public ModerationDecisionResponse rejectPlaceSuggestion(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.rejectPlaceSuggestion(id, moderator.userId());
    }

    @PostMapping("/reviews/{id}/approve")
    public ModerationDecisionResponse approveReview(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.approveReview(id, moderator.userId());
    }

    @PostMapping("/reviews/{id}/reject")
    public ModerationDecisionResponse rejectReview(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.rejectReview(id, moderator.userId());
    }

    @PostMapping("/lost-pet-reports/{id}/approve")
    public ModerationDecisionResponse approveLostPetReport(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.approveLostPetReport(id, moderator.userId());
    }

    @PostMapping("/lost-pet-reports/{id}/reject")
    public ModerationDecisionResponse rejectLostPetReport(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.rejectLostPetReport(id, moderator.userId());
    }

    @PostMapping("/community-posts/{id}/approve")
    public ModerationDecisionResponse approveCommunityPost(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.approveCommunityPost(id, moderator.userId());
    }

    @PostMapping("/community-posts/{id}/reject")
    public ModerationDecisionResponse rejectCommunityPost(
            @AuthenticationPrincipal AuthenticatedUser moderator,
            @PathVariable UUID id
    ) {
        return moderation.rejectCommunityPost(id, moderator.userId());
    }
}
