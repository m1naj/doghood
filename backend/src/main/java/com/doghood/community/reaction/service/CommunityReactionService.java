package com.doghood.community.reaction.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.api.exception.CommunityCommentNotFoundException;
import com.doghood.community.api.exception.CommunityPostNotFoundException;
import com.doghood.community.domain.CommunityComment;
import com.doghood.community.domain.CommunityCommentStatus;
import com.doghood.community.domain.CommunityPost;
import com.doghood.community.domain.CommunityPostStatus;
import com.doghood.community.reaction.api.dto.ReactionSummaryResponse;
import com.doghood.community.reaction.api.exception.CommunityReactionValidationException;
import com.doghood.community.reaction.domain.ReactionTargetType;
import com.doghood.community.reaction.domain.ReactionType;
import com.doghood.community.reaction.repo.CommunityReactionRepository;
import com.doghood.community.repo.CommunityCommentRepository;
import com.doghood.community.repo.CommunityPostRepository;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reactions (SUPPORT / PAW) on published community posts and comments.
 * Reactions have no pre-moderation or notifications, are rate-limited per user,
 * and counts exclude authors hidden from the viewer by mutual blocks.
 */
@Service
public class CommunityReactionService {

    private static final List<UUID> NO_HIDDEN_AUTHORS =
            List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

    private final CommunityReactionRepository reactions;
    private final CommunityPostRepository posts;
    private final CommunityCommentRepository comments;
    private final BlockVisibilityService blockVisibility;
    private final RateLimitService rateLimits;

    public CommunityReactionService(
            CommunityReactionRepository reactions,
            CommunityPostRepository posts,
            CommunityCommentRepository comments,
            BlockVisibilityService blockVisibility,
            RateLimitService rateLimits
    ) {
        this.reactions = reactions;
        this.posts = posts;
        this.comments = comments;
        this.blockVisibility = blockVisibility;
        this.rateLimits = rateLimits;
    }

    @Transactional
    public ReactionSummaryResponse setPostReaction(
            AuthenticatedUser user,
            UUID postId,
            ReactionType reaction
    ) {
        return setReaction(user, ReactionTargetType.COMMUNITY_POST, postId, reaction);
    }

    @Transactional
    public ReactionSummaryResponse removePostReaction(AuthenticatedUser user, UUID postId) {
        return removeReaction(user, ReactionTargetType.COMMUNITY_POST, postId);
    }

    @Transactional
    public ReactionSummaryResponse setCommentReaction(
            AuthenticatedUser user,
            UUID commentId,
            ReactionType reaction
    ) {
        return setReaction(user, ReactionTargetType.COMMUNITY_COMMENT, commentId, reaction);
    }

    @Transactional
    public ReactionSummaryResponse removeCommentReaction(AuthenticatedUser user, UUID commentId) {
        return removeReaction(user, ReactionTargetType.COMMUNITY_COMMENT, commentId);
    }

    private ReactionSummaryResponse setReaction(
            AuthenticatedUser user,
            ReactionTargetType targetType,
            UUID targetId,
            ReactionType reaction
    ) {
        rateLimits.enforce(
                RateLimitRule.COMMUNITY_REACTION_USER,
                "user",
                user.userId().toString()
        );
        if (reaction == null) {
            throw new CommunityReactionValidationException();
        }
        Set<UUID> hidden = requireReactableTarget(user.userId(), targetType, targetId);
        reactions.upsert(
                UUID.randomUUID().toString(),
                user.userId().toString(),
                targetType.name(),
                targetId.toString(),
                reaction.name()
        );
        return buildSummary(user.userId(), targetType, targetId, hidden, reaction);
    }

    private ReactionSummaryResponse removeReaction(
            AuthenticatedUser user,
            ReactionTargetType targetType,
            UUID targetId
    ) {
        rateLimits.enforce(
                RateLimitRule.COMMUNITY_REACTION_USER,
                "user",
                user.userId().toString()
        );
        Set<UUID> hidden = requireKnownTarget(targetType, targetId, user.userId(), false);
        reactions.deleteOwn(user.userId(), targetType, targetId);
        return buildSummary(user.userId(), targetType, targetId, hidden, null);
    }

    @Transactional(readOnly = true)
    public Map<UUID, ReactionSummaryResponse> summariesForPosts(
            UUID viewerId,
            Collection<UUID> postIds
    ) {
        return summaries(viewerId, ReactionTargetType.COMMUNITY_POST, postIds);
    }

    @Transactional(readOnly = true)
    public Map<UUID, ReactionSummaryResponse> summariesForComments(
            UUID viewerId,
            Collection<UUID> commentIds
    ) {
        return summaries(viewerId, ReactionTargetType.COMMUNITY_COMMENT, commentIds);
    }

    @Transactional(readOnly = true)
    public ReactionSummaryResponse summaryForPost(UUID viewerId, UUID postId) {
        return summary(viewerId, ReactionTargetType.COMMUNITY_POST, postId);
    }

    @Transactional
    public void deleteForPost(UUID postId) {
        // Comment targets must be removed before the post delete cascades comments.
        reactions.deleteReactionsOnPostComments(postId);
        reactions.deletePostReactions(postId);
    }

    @Transactional
    public void deleteForComment(UUID commentId) {
        reactions.deleteCommentReactions(commentId);
    }

    private ReactionSummaryResponse summary(
            UUID viewerId,
            ReactionTargetType targetType,
            UUID targetId
    ) {
        Set<UUID> hidden = hiddenAuthors(viewerId);
        ReactionType myReaction = viewerId == null
                ? null
                : reactions.findAllByUserIdAndTargetTypeAndTargetIdIn(
                                viewerId, targetType, List.of(targetId))
                        .stream()
                        .filter(row -> row.getTargetId().equals(targetId))
                        .map(row -> row.getReaction())
                        .findFirst()
                        .orElse(null);
        return buildSummary(viewerId, targetType, targetId, hidden, myReaction);
    }

    private Map<UUID, ReactionSummaryResponse> summaries(
            UUID viewerId,
            ReactionTargetType targetType,
            Collection<UUID> targetIds
    ) {
        if (targetIds == null || targetIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = new ArrayList<>(new java.util.LinkedHashSet<>(targetIds));
        Set<UUID> hidden = hiddenAuthors(viewerId);
        List<UUID> excluded = hidden.isEmpty() ? NO_HIDDEN_AUTHORS : new ArrayList<>(hidden);
        Map<UUID, Map<ReactionType, Long>> countsByTarget = new HashMap<>();
        for (Object[] row : reactions.countByTargetIds(targetType, ids, excluded)) {
            UUID targetId = row[0] instanceof UUID uuid ? uuid : UUID.fromString(String.valueOf(row[0]));
            ReactionType type = ReactionType.valueOf(String.valueOf(row[1]));
            long count = ((Number) row[2]).longValue();
            countsByTarget
                    .computeIfAbsent(targetId, key -> emptyCounts())
                    .put(type, count);
        }
        Map<UUID, ReactionType> mineByTarget = new HashMap<>();
        if (viewerId != null) {
            for (var row : reactions.findAllByUserIdAndTargetTypeAndTargetIdIn(viewerId, targetType, ids)) {
                mineByTarget.put(row.getTargetId(), row.getReaction());
            }
        }
        Map<UUID, ReactionSummaryResponse> result = new HashMap<>();
        for (UUID id : ids) {
            result.put(id, toSummary(
                    id,
                    targetType,
                    countsByTarget.getOrDefault(id, emptyCounts()),
                    mineByTarget.get(id)
            ));
        }
        return result;
    }

    private ReactionSummaryResponse buildSummary(
            UUID viewerId,
            ReactionTargetType targetType,
            UUID targetId,
            Set<UUID> hidden,
            ReactionType myReaction
    ) {
        List<UUID> excluded = hidden.isEmpty() ? NO_HIDDEN_AUTHORS : new ArrayList<>(hidden);
        Map<ReactionType, Long> counts = emptyCounts();
        for (Object[] row : reactions.countByTargetIds(targetType, List.of(targetId), excluded)) {
            ReactionType type = ReactionType.valueOf(String.valueOf(row[1]));
            counts.put(type, ((Number) row[2]).longValue());
        }
        ReactionType own = myReaction;
        if (viewerId != null && own == null) {
            own = reactions.findAllByUserIdAndTargetTypeAndTargetIdIn(
                            viewerId, targetType, List.of(targetId))
                    .stream()
                    .filter(row -> row.getTargetId().equals(targetId))
                    .map(row -> row.getReaction())
                    .findFirst()
                    .orElse(null);
        }
        return toSummary(targetId, targetType, counts, own);
    }

    private static ReactionSummaryResponse toSummary(
            UUID targetId,
            ReactionTargetType targetType,
            Map<ReactionType, Long> counts,
            ReactionType myReaction
    ) {
        Map<ReactionType, Long> ordered = new java.util.LinkedHashMap<>();
        long total = 0L;
        for (ReactionType type : ReactionType.values()) {
            long value = counts.getOrDefault(type, 0L);
            ordered.put(type, value);
            total += value;
        }
        return new ReactionSummaryResponse(targetId, targetType, ordered, total, myReaction);
    }

    private static Map<ReactionType, Long> emptyCounts() {
        Map<ReactionType, Long> counts = new EnumMap<>(ReactionType.class);
        for (ReactionType type : ReactionType.values()) {
            counts.put(type, 0L);
        }
        return counts;
    }

    private Set<UUID> hiddenAuthors(UUID viewerId) {
        return viewerId == null ? Set.of() : blockVisibility.hiddenAuthorIds(viewerId);
    }

    /**
     * Target must exist, be publicly readable and not be authored by someone
     * hidden from the reactor by a mutual block.
     */
    private Set<UUID> requireReactableTarget(
            UUID userId,
            ReactionTargetType targetType,
            UUID targetId
    ) {
        return requireKnownTarget(targetType, targetId, userId, true);
    }

    private Set<UUID> requireKnownTarget(
            ReactionTargetType targetType,
            UUID targetId,
            UUID userId,
            boolean enforceBlockVisibility
    ) {
        Set<UUID> hidden = hiddenAuthors(userId);
        if (targetType == ReactionTargetType.COMMUNITY_POST) {
            CommunityPost post = posts.findById(targetId)
                    .filter(candidate -> candidate.getStatus() == CommunityPostStatus.PUBLISHED)
                    .orElseThrow(CommunityPostNotFoundException::new);
            if (enforceBlockVisibility && hidden.contains(post.getAuthorId())) {
                throw new CommunityPostNotFoundException();
            }
            return hidden;
        }
        CommunityComment comment = comments.findById(targetId)
                .filter(candidate -> candidate.getStatus() == CommunityCommentStatus.PUBLISHED)
                .orElseThrow(CommunityCommentNotFoundException::new);
        CommunityPost post = posts.findById(comment.getPostId())
                .filter(candidate -> candidate.getStatus() == CommunityPostStatus.PUBLISHED)
                .orElseThrow(CommunityCommentNotFoundException::new);
        if (enforceBlockVisibility
                && (hidden.contains(post.getAuthorId()) || hidden.contains(comment.getAuthorId()))) {
            throw new CommunityCommentNotFoundException();
        }
        return hidden;
    }
}
