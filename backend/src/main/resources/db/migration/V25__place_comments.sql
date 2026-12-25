-- P2-6: comments on published places with pre-moderation, trusted-publisher
-- auto-publication, moderation queue/appeals, reports and blocking support.

CREATE TABLE place_comments (
    id uuid PRIMARY KEY,
    place_id uuid NOT NULL REFERENCES places(id) ON DELETE CASCADE,
    author_id uuid NOT NULL REFERENCES app_users(id),
    body varchar(1000) NOT NULL,
    moderation_status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    published_at timestamptz,
    moderated_by uuid REFERENCES app_users(id),
    moderated_at timestamptz,
    rejection_reason varchar(24),
    rejection_comment varchar(500),
    auto_published boolean NOT NULL DEFAULT false,
    CONSTRAINT place_comments_status_allowed CHECK (
        moderation_status IN ('NEEDS_REVIEW', 'PUBLISHED', 'REJECTED')
    ),
    CONSTRAINT place_comments_body_length CHECK (
        char_length(btrim(body)) BETWEEN 1 AND 1000
    ),
    CONSTRAINT place_comments_moderation_state CHECK (
        (
            moderation_status = 'NEEDS_REVIEW'
            AND moderated_at IS NULL
            AND moderated_by IS NULL
            AND auto_published = false
        )
        OR (
            moderation_status = 'PUBLISHED'
            AND published_at IS NOT NULL
            AND (
                (auto_published = true AND moderated_at IS NULL AND moderated_by IS NULL)
                OR (auto_published = false AND moderated_at IS NOT NULL AND moderated_by IS NOT NULL)
            )
        )
        OR (
            moderation_status = 'REJECTED'
            AND published_at IS NULL
            AND auto_published = false
            AND moderated_at IS NOT NULL
            AND moderated_by IS NOT NULL
        )
    ),
    CONSTRAINT place_comments_published_after_creation CHECK (
        published_at IS NULL OR published_at >= created_at
    )
);

CREATE INDEX place_comments_place_idx
    ON place_comments (place_id, moderation_status, created_at DESC, id DESC);
CREATE INDEX place_comments_queue_idx
    ON place_comments (moderation_status, created_at ASC, id ASC);
CREATE INDEX place_comments_author_idx
    ON place_comments (author_id, created_at DESC, id DESC);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_action_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_action_allowed CHECK (
    action IN (
        'PLACE_APPROVED', 'PLACE_REJECTED',
        'REVIEW_PUBLISHED', 'REVIEW_REJECTED',
        'LOST_PET_APPROVED', 'LOST_PET_REJECTED',
        'COMMUNITY_POST_PUBLISHED', 'COMMUNITY_POST_REJECTED',
        'COMMUNITY_COMMENT_PUBLISHED', 'COMMUNITY_COMMENT_REJECTED',
        'PLACE_COMMENT_PUBLISHED', 'PLACE_COMMENT_REJECTED',
        'PLACE_APPEAL_UPHELD', 'PLACE_APPEAL_OVERTURNED',
        'REVIEW_APPEAL_UPHELD', 'REVIEW_APPEAL_OVERTURNED',
        'LOST_PET_APPEAL_UPHELD', 'LOST_PET_APPEAL_OVERTURNED',
        'COMMUNITY_POST_APPEAL_UPHELD', 'COMMUNITY_POST_APPEAL_OVERTURNED',
        'COMMUNITY_COMMENT_APPEAL_UPHELD', 'COMMUNITY_COMMENT_APPEAL_OVERTURNED',
        'PLACE_COMMENT_APPEAL_UPHELD', 'PLACE_COMMENT_APPEAL_OVERTURNED',
        'USER_ROLE_CHANGED', 'USER_BLOCKED', 'USER_UNBLOCKED',
        'USER_TRUST_GRANTED', 'USER_TRUST_REVOKED',
        'REPORT_RESOLVED', 'REPORT_DISMISSED',
        'QUARANTINE_PURGED', 'ACCOUNT_DELETED'
    )
);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_target_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_target_allowed CHECK (
    target_type IN (
        'PLACE_SUGGESTION', 'PLACE_REVIEW', 'PLACE_COMMENT', 'LOST_PET_REPORT',
        'COMMUNITY_POST', 'COMMUNITY_COMMENT', 'USER', 'CONTENT_REPORT',
        'QUARANTINE_FILE'
    )
);

ALTER TABLE moderation_appeals DROP CONSTRAINT moderation_appeals_target_type_allowed;
ALTER TABLE moderation_appeals ADD CONSTRAINT moderation_appeals_target_type_allowed CHECK (
    target_type IN (
        'PLACE_SUGGESTION', 'PLACE_REVIEW', 'PLACE_COMMENT', 'LOST_PET_REPORT',
        'COMMUNITY_POST', 'COMMUNITY_COMMENT'
    )
);

ALTER TABLE content_reports DROP CONSTRAINT content_reports_target_type_allowed;
ALTER TABLE content_reports ADD CONSTRAINT content_reports_target_type_allowed CHECK (
    target_type IN (
        'PLACE_REVIEW', 'PLACE_COMMENT', 'LOST_PET_REPORT', 'COMMUNITY_POST',
        'PUBLIC_DOG_CARD', 'COMMUNITY_COMMENT'
    )
);

ALTER TABLE user_blocks DROP CONSTRAINT user_blocks_target_type_allowed;
ALTER TABLE user_blocks ADD CONSTRAINT user_blocks_target_type_allowed CHECK (
    target_type IN (
        'COMMUNITY_POST', 'LOST_PET_REPORT', 'PLACE_REVIEW', 'PLACE_COMMENT',
        'PUBLIC_DOG_CARD', 'COMMUNITY_COMMENT'
    )
);
