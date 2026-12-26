-- P2-13: moderated photos of place cards (private storage, AV scan, EXIF/GPS
-- stripping, quarantine support, moderation queue/appeals and cascade cleanup).

CREATE TABLE place_photos (
    id uuid PRIMARY KEY,
    place_id uuid NOT NULL REFERENCES places(id) ON DELETE CASCADE,
    author_id uuid NOT NULL REFERENCES app_users(id),
    storage_key varchar(255) NOT NULL UNIQUE,
    mime_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    antivirus_checked_at timestamptz,
    metadata_stripped boolean NOT NULL DEFAULT false,
    moderation_status varchar(16) NOT NULL DEFAULT 'NEEDS_REVIEW',
    published_at timestamptz,
    moderated_by uuid REFERENCES app_users(id),
    moderated_at timestamptz,
    rejection_reason varchar(24),
    rejection_comment varchar(500),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT place_photos_size_positive CHECK (size_bytes > 0),
    CONSTRAINT place_photos_mime_allowed CHECK (
        mime_type IN ('image/jpeg', 'image/png', 'image/webp')
    ),
    CONSTRAINT place_photos_status_allowed CHECK (
        moderation_status IN ('NEEDS_REVIEW', 'PUBLISHED', 'REJECTED')
    ),
    CONSTRAINT place_photos_moderation_state CHECK (
        (
            moderation_status = 'NEEDS_REVIEW'
            AND published_at IS NULL
            AND moderated_by IS NULL
            AND moderated_at IS NULL
            AND rejection_reason IS NULL
        )
        OR (
            moderation_status = 'PUBLISHED'
            AND published_at IS NOT NULL
            AND moderated_by IS NOT NULL
            AND moderated_at IS NOT NULL
            AND rejection_reason IS NULL
        )
        OR (
            moderation_status = 'REJECTED'
            AND published_at IS NULL
            AND moderated_by IS NOT NULL
            AND moderated_at IS NOT NULL
            AND rejection_reason IS NOT NULL
        )
    ),
    CONSTRAINT place_photos_published_after_creation CHECK (
        published_at IS NULL OR published_at >= created_at
    )
);

CREATE INDEX place_photos_place_idx
    ON place_photos (place_id, moderation_status, published_at DESC, id DESC);
CREATE INDEX place_photos_queue_idx
    ON place_photos (moderation_status, created_at ASC, id ASC);
CREATE INDEX place_photos_author_idx
    ON place_photos (author_id, created_at DESC, id DESC);

ALTER TABLE quarantined_files
    ADD COLUMN place_id uuid REFERENCES places(id) ON DELETE CASCADE;

ALTER TABLE quarantined_files
    DROP CONSTRAINT quarantined_files_target_present;

ALTER TABLE quarantined_files
    ADD CONSTRAINT quarantined_files_target_present CHECK (
        dog_id IS NOT NULL
        OR lost_pet_report_id IS NOT NULL
        OR community_post_id IS NOT NULL
        OR avatar_user_id IS NOT NULL
        OR community_comment_id IS NOT NULL
        OR place_id IS NOT NULL
    );

CREATE INDEX quarantined_files_place_idx
    ON quarantined_files (place_id);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_action_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_action_allowed CHECK (
    action IN (
        'PLACE_APPROVED', 'PLACE_REJECTED',
        'REVIEW_PUBLISHED', 'REVIEW_REJECTED',
        'LOST_PET_APPROVED', 'LOST_PET_REJECTED',
        'COMMUNITY_POST_PUBLISHED', 'COMMUNITY_POST_REJECTED',
        'COMMUNITY_COMMENT_PUBLISHED', 'COMMUNITY_COMMENT_REJECTED',
        'PLACE_COMMENT_PUBLISHED', 'PLACE_COMMENT_REJECTED',
        'PLACE_PHOTO_PUBLISHED', 'PLACE_PHOTO_REJECTED',
        'PLACE_APPEAL_UPHELD', 'PLACE_APPEAL_OVERTURNED',
        'REVIEW_APPEAL_UPHELD', 'REVIEW_APPEAL_OVERTURNED',
        'LOST_PET_APPEAL_UPHELD', 'LOST_PET_APPEAL_OVERTURNED',
        'COMMUNITY_POST_APPEAL_UPHELD', 'COMMUNITY_POST_APPEAL_OVERTURNED',
        'COMMUNITY_COMMENT_APPEAL_UPHELD', 'COMMUNITY_COMMENT_APPEAL_OVERTURNED',
        'PLACE_COMMENT_APPEAL_UPHELD', 'PLACE_COMMENT_APPEAL_OVERTURNED',
        'PLACE_PHOTO_APPEAL_UPHELD', 'PLACE_PHOTO_APPEAL_OVERTURNED',
        'USER_ROLE_CHANGED', 'USER_BLOCKED', 'USER_UNBLOCKED',
        'USER_TRUST_GRANTED', 'USER_TRUST_REVOKED',
        'REPORT_RESOLVED', 'REPORT_DISMISSED',
        'QUARANTINE_PURGED', 'ACCOUNT_DELETED'
    )
);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_target_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_target_allowed CHECK (
    target_type IN (
        'PLACE_SUGGESTION', 'PLACE_REVIEW', 'PLACE_COMMENT', 'PLACE_PHOTO',
        'LOST_PET_REPORT', 'COMMUNITY_POST', 'COMMUNITY_COMMENT', 'USER',
        'CONTENT_REPORT', 'QUARANTINE_FILE'
    )
);

ALTER TABLE moderation_appeals DROP CONSTRAINT moderation_appeals_target_type_allowed;
ALTER TABLE moderation_appeals ADD CONSTRAINT moderation_appeals_target_type_allowed CHECK (
    target_type IN (
        'PLACE_SUGGESTION', 'PLACE_REVIEW', 'PLACE_COMMENT', 'PLACE_PHOTO',
        'LOST_PET_REPORT', 'COMMUNITY_POST', 'COMMUNITY_COMMENT'
    )
);
