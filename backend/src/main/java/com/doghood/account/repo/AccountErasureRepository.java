package com.doghood.account.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Transactional erasure statements for an account. The caller owns the
 * transaction and tombstones the app_users row afterwards (keeping only a
 * non-personal id for anonymized audit references).
 */
@Repository
public class AccountErasureRepository {

    private final JdbcTemplate jdbc;

    public AccountErasureRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> findStorageKeys(UUID userId) {
        return jdbc.queryForList("""
                SELECT storage_key FROM attachments WHERE owner_id = ?
                UNION
                SELECT storage_key FROM lost_pet_report_photos WHERE owner_id = ?
                UNION
                SELECT storage_key FROM quarantined_files WHERE owner_id = ?
                UNION
                SELECT storage_key FROM community_post_photos WHERE owner_id = ?
                UNION
                SELECT storage_key FROM profile_avatars WHERE user_id = ?
                UNION
                SELECT photo.storage_key FROM community_comment_photos photo
                JOIN community_comments comment ON comment.id = photo.comment_id
                WHERE photo.owner_id = ?
                   OR comment.author_id = ?
                   OR comment.post_id IN (
                       SELECT post.id FROM community_posts post WHERE post.author_id = ?
                   )
                UNION
                SELECT file.storage_key FROM quarantined_files file
                WHERE file.community_comment_id IN (
                    SELECT comment.id FROM community_comments comment
                    WHERE comment.author_id = ?
                       OR comment.post_id IN (
                           SELECT post.id FROM community_posts post WHERE post.author_id = ?
                       )
                )
                UNION
                SELECT storage_key FROM place_photos WHERE author_id = ?
                UNION
                SELECT photo.storage_key FROM place_photos photo
                WHERE photo.place_id IN (
                    SELECT ps.place_id FROM place_suggestions ps
                    WHERE ps.suggested_by = ?
                      AND NOT EXISTS (SELECT 1 FROM place_reviews pr WHERE pr.place_id = ps.place_id)
                )
                UNION
                SELECT file.storage_key FROM quarantined_files file
                WHERE file.place_id IN (
                    SELECT ps.place_id FROM place_suggestions ps
                    WHERE ps.suggested_by = ?
                      AND NOT EXISTS (SELECT 1 FROM place_reviews pr WHERE pr.place_id = ps.place_id)
                )
                """, String.class,
                userId, userId, userId, userId, userId, userId, userId, userId, userId, userId,
                userId, userId, userId);
    }

    public void eraseOwnedContent(UUID userId, String email) {
        List<UUID> suggestedPlaceIds = jdbc.queryForList(
                "SELECT place_id FROM place_suggestions WHERE suggested_by = ?",
                UUID.class,
                userId
        );

        jdbc.update("DELETE FROM place_photos WHERE author_id = ?", userId);
        jdbc.update("DELETE FROM place_comments WHERE author_id = ?", userId);
        jdbc.update("DELETE FROM place_reviews WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM place_suggestions WHERE suggested_by = ?", userId);
        for (UUID placeId : suggestedPlaceIds) {
            // A card that other owners already reviewed stays as shared, non-personal place data.
            jdbc.update("""
                    DELETE FROM places p
                    WHERE p.id = ?
                      AND NOT EXISTS (SELECT 1 FROM place_reviews pr WHERE pr.place_id = p.id)
                    """, placeId);
        }
        jdbc.update("DELETE FROM lost_pet_report_photos WHERE owner_id = ?", userId);
        jdbc.update("DELETE FROM lost_pet_reports WHERE author_id = ?", userId);
        // Community reactions: own reactions and reactions on the user's posts/comments.
        jdbc.update("DELETE FROM community_reactions WHERE user_id = ?", userId);
        jdbc.update("""
                DELETE FROM community_reactions
                WHERE target_type = 'COMMUNITY_COMMENT'
                  AND target_id IN (SELECT id FROM community_comments WHERE author_id = ?)
                """, userId);
        jdbc.update("""
                DELETE FROM community_reactions
                WHERE target_type = 'COMMUNITY_COMMENT'
                  AND target_id IN (
                      SELECT cc.id FROM community_comments cc
                      JOIN community_posts cp ON cp.id = cc.post_id
                      WHERE cp.author_id = ?
                  )
                """, userId);
        jdbc.update("""
                DELETE FROM community_reactions
                WHERE target_type = 'COMMUNITY_POST'
                  AND target_id IN (SELECT id FROM community_posts WHERE author_id = ?)
                """, userId);
        jdbc.update("DELETE FROM community_comment_photos WHERE owner_id = ?", userId);
        jdbc.update("DELETE FROM community_comments WHERE author_id = ?", userId);
        jdbc.update("DELETE FROM community_post_photos WHERE owner_id = ?", userId);
        jdbc.update("DELETE FROM community_posts WHERE author_id = ?", userId);
        jdbc.update("DELETE FROM moderation_appeals WHERE appellant_id = ?", userId);
        jdbc.update("DELETE FROM content_reports WHERE reporter_id = ?", userId);

        // Family links: remove the caller's household membership and invites addressed to them.
        // Attachments belong to the dog's owner, so deleting a member account never removes
        // files/health data of another family's dog; shared rows keep only anonymized tombstone ids.
        jdbc.update(
                "DELETE FROM household_members WHERE owner_id = ? OR member_user_id = ?",
                userId, userId);
        jdbc.update(
                "DELETE FROM household_invitations WHERE owner_id = ? OR invitee_email = lower(?)",
                userId, email);

        // Dogs cascade attachments, health journal, reminders/completions and quarantine rows.
        jdbc.update("DELETE FROM dogs WHERE owner_id = ?", userId);
        jdbc.update("DELETE FROM attachments WHERE owner_id = ?", userId);
        jdbc.update("DELETE FROM quarantined_files WHERE owner_id = ?", userId);

        // Public author profile, avatar and follow relationships.
        jdbc.update("DELETE FROM profile_avatars WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM author_follows WHERE follower_id = ? OR followee_id = ?", userId, userId);
        jdbc.update("DELETE FROM owner_profiles WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM auth_sessions WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM email_verification_tokens WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM email_outbox WHERE lower(recipient_email) = lower(?)", email);

        // Notifications (P1-3): preferences, push subscriptions and queued push payloads.
        jdbc.update("DELETE FROM push_outbox WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM push_subscriptions WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM notification_preferences WHERE user_id = ?", userId);

        // Phone verification codes and trusted-publisher fields are personal data.
        jdbc.update("DELETE FROM phone_verification_codes WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM telegram_phone_links WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ? OR blocked_id = ?", userId, userId);
    }
}
