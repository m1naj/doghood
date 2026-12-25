package com.doghood.community.reaction.repo;

import com.doghood.community.reaction.domain.CommunityReaction;
import com.doghood.community.reaction.domain.ReactionTargetType;
import com.doghood.community.reaction.domain.ReactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface CommunityReactionRepository extends JpaRepository<CommunityReaction, UUID> {

    /**
     * Atomic idempotent set/switch: inserts a reaction or changes an existing
     * (user, target) reaction; an unchanged repeat is a no-op (0 rows).
     */
    @Modifying
    @Query(value = """
            INSERT INTO community_reactions
                (id, user_id, target_type, target_id, reaction, created_at, updated_at)
            VALUES
                (CAST(:id AS uuid), CAST(:userId AS uuid), :targetType, CAST(:targetId AS uuid),
                 :reaction, now(), now())
            ON CONFLICT (user_id, target_type, target_id)
            DO UPDATE SET reaction = EXCLUDED.reaction, updated_at = now()
            WHERE community_reactions.reaction <> EXCLUDED.reaction
            """, nativeQuery = true)
    int upsert(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("targetType") String targetType,
            @Param("targetId") String targetId,
            @Param("reaction") String reaction
    );

    @Modifying
    @Query("""
            delete from CommunityReaction reaction
            where reaction.userId = :userId
              and reaction.targetType = :targetType
              and reaction.targetId = :targetId
            """)
    int deleteOwn(
            @Param("userId") UUID userId,
            @Param("targetType") ReactionTargetType targetType,
            @Param("targetId") UUID targetId
    );

    @Query("""
            select reaction.targetId, reaction.reaction, count(reaction)
            from CommunityReaction reaction
            where reaction.targetType = :targetType
              and reaction.targetId in :targetIds
              and reaction.userId not in :excludedUserIds
            group by reaction.targetId, reaction.reaction
            """)
    List<Object[]> countByTargetIds(
            @Param("targetType") ReactionTargetType targetType,
            @Param("targetIds") Collection<UUID> targetIds,
            @Param("excludedUserIds") Collection<UUID> excludedUserIds
    );

    List<CommunityReaction> findAllByUserIdAndTargetTypeAndTargetIdIn(
            UUID userId,
            ReactionTargetType targetType,
            Collection<UUID> targetIds
    );

    List<CommunityReaction> findAllByUserIdOrderByCreatedAtDescIdDesc(UUID userId);

    @Modifying
    @Query(value = "DELETE FROM community_reactions WHERE target_type = 'COMMUNITY_POST' AND target_id = :postId",
            nativeQuery = true)
    int deletePostReactions(@Param("postId") UUID postId);

    @Modifying
    @Query(value = "DELETE FROM community_reactions WHERE target_type = 'COMMUNITY_COMMENT' AND target_id = :commentId",
            nativeQuery = true)
    int deleteCommentReactions(@Param("commentId") UUID commentId);

    @Modifying
    @Query(value = """
            DELETE FROM community_reactions
            WHERE target_type = 'COMMUNITY_COMMENT'
              AND target_id IN (SELECT id FROM community_comments WHERE post_id = :postId)
            """, nativeQuery = true)
    int deleteReactionsOnPostComments(@Param("postId") UUID postId);
}
