package com.doghood.community.reaction.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;
import com.doghood.community.reaction.api.dto.SetReactionRequest;
import com.doghood.community.reaction.service.CommunityReactionService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/community")
public class CommunityReactionController {

    private final CommunityReactionService reactions;

    public CommunityReactionController(CommunityReactionService reactions) {
        this.reactions = reactions;
    }

    @PutMapping("/posts/{postId}/reaction")
    public ReactionSummaryResponse setPostReaction(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID postId,
            @Valid @RequestBody SetReactionRequest request
    ) {
        return reactions.setPostReaction(user, postId, request.reaction());
    }

    @DeleteMapping("/posts/{postId}/reaction")
    public ReactionSummaryResponse removePostReaction(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID postId
    ) {
        return reactions.removePostReaction(user, postId);
    }

    @PutMapping("/comments/{commentId}/reaction")
    public ReactionSummaryResponse setCommentReaction(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID commentId,
            @Valid @RequestBody SetReactionRequest request
    ) {
        return reactions.setCommentReaction(user, commentId, request.reaction());
    }

    @DeleteMapping("/comments/{commentId}/reaction")
    public ReactionSummaryResponse removeCommentReaction(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID commentId
    ) {
        return reactions.removeCommentReaction(user, commentId);
    }
}
