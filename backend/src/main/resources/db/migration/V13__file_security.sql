-- P0-3: file security metadata, private quarantine and audit extension.

ALTER TABLE attachments
    ADD COLUMN antivirus_checked_at timestamptz,
    ADD COLUMN metadata_stripped boolean NOT NULL DEFAULT false;

CREATE TABLE quarantined_files (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    dog_id uuid NOT NULL REFERENCES dogs(id) ON DELETE CASCADE,
    storage_key varchar(255) NOT NULL UNIQUE,
    mime_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    signature varchar(200),
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    purged_by uuid REFERENCES app_users(id),
    purged_at timestamptz,
    CONSTRAINT quarantined_files_size_positive CHECK (size_bytes > 0),
    CONSTRAINT quarantined_files_mime_allowed CHECK (
        mime_type IN ('image/jpeg', 'image/png', 'image/webp', 'application/pdf')
    ),
    CONSTRAINT quarantined_files_status_allowed CHECK (
        status IN ('QUARANTINED', 'PURGED')
    ),
    CONSTRAINT quarantined_files_purged_state CHECK (
        (status = 'QUARANTINED') = (purged_at IS NULL)
        AND (purged_by IS NULL) = (purged_at IS NULL)
    )
);

CREATE INDEX quarantined_files_queue_idx
    ON quarantined_files (status, created_at, id);
CREATE INDEX quarantined_files_dog_idx ON quarantined_files (dog_id);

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
        'QUARANTINE_PURGED'
    )
);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_target_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_target_allowed CHECK (
    target_type IN (
        'PLACE_SUGGESTION', 'PLACE_REVIEW', 'LOST_PET_REPORT', 'COMMUNITY_POST',
        'USER', 'CONTENT_REPORT', 'QUARANTINE_FILE'
    )
);
