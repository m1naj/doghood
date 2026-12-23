-- P0-4: account deletion tombstones and account lifecycle audit.

ALTER TABLE app_users
    ADD COLUMN deleted_at timestamptz;

ALTER TABLE app_users
    ADD CONSTRAINT app_users_deleted_state CHECK (
        deleted_at IS NULL OR (enabled = false AND role = 'USER')
    ),
    ADD CONSTRAINT app_users_deleted_email CHECK (
        deleted_at IS NULL OR email LIKE 'deleted+%@deleted.invalid'
    );

CREATE INDEX app_users_active_created_idx
    ON app_users (created_at DESC, id DESC)
    WHERE deleted_at IS NULL;

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_action_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_action_allowed CHECK (
    action IN (
        'PLACE_APPROVED', 'PLACE_REJECTED',
        'REVIEW_PUBLISHED', 'REVIEW_REJECTED',
        'LOST_PET_APPROVED', 'LOST_PET_REJECTED',
        'COMMUNITY_POST_PUBLISHED', 'COMMUNITY_POST_REJECTED',
        'PLACE_APPEAL_UPHELD', 'PLACE_APPEAL_OVERTURNED',
        'REVIEW_APPEAL_UPHELD', 'REVIEW_APPEAL_OVERTURNED',
        'LOST_PET_APPEAL_UPHELD', 'LOST_PET_APPEAL_OVERTURNED',
        'COMMUNITY_POST_APPEAL_UPHELD', 'COMMUNITY_POST_APPEAL_OVERTURNED',
        'USER_ROLE_CHANGED', 'USER_BLOCKED', 'USER_UNBLOCKED',
        'REPORT_RESOLVED', 'REPORT_DISMISSED',
        'QUARANTINE_PURGED',
        'ACCOUNT_DELETED'
    )
);
