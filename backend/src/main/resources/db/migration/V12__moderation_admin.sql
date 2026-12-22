-- P0-2: rejection reasons, appeals, content reports, admin blocks and expanded audit.

-- Audit journal: allow new action kinds and structured details (codes/ids only).
ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_action_allowed;
ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_target_allowed;
ALTER TABLE moderation_actions ALTER COLUMN action TYPE varchar(40);
ALTER TABLE moderation_actions ADD COLUMN details varchar(500);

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
        'REPORT_RESOLVED', 'REPORT_DISMISSED'
    )
);
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_target_allowed CHECK (
    target_type IN (
        'PLACE_SUGGESTION', 'PLACE_REVIEW', 'LOST_PET_REPORT', 'COMMUNITY_POST',
        'USER', 'CONTENT_REPORT'
    )
);
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_details_length CHECK (
    details IS NULL OR char_length(btrim(details)) BETWEEN 1 AND 500
);

-- Rejection reason + comment on every moderatable publication.
ALTER TABLE place_suggestions
    ADD COLUMN rejection_reason varchar(24),
    ADD COLUMN rejection_comment varchar(500);
UPDATE place_suggestions SET rejection_reason = 'OTHER' WHERE status = 'REJECTED';
ALTER TABLE place_suggestions
    ADD CONSTRAINT place_suggestions_rejection_reason_allowed CHECK (
        rejection_reason IS NULL OR rejection_reason IN (
            'SPAM', 'OFF_TOPIC', 'INACCURATE', 'PERSONAL_DATA', 'OFFENSIVE', 'DUPLICATE', 'OTHER'
        )
    ),
    ADD CONSTRAINT place_suggestions_rejection_state CHECK (
        (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT place_suggestions_rejection_comment_length CHECK (
        rejection_comment IS NULL OR char_length(btrim(rejection_comment)) BETWEEN 3 AND 500
    );

ALTER TABLE place_reviews
    ADD COLUMN rejection_reason varchar(24),
    ADD COLUMN rejection_comment varchar(500);
UPDATE place_reviews SET rejection_reason = 'OTHER' WHERE moderation_status = 'REJECTED';
ALTER TABLE place_reviews
    ADD CONSTRAINT place_reviews_rejection_reason_allowed CHECK (
        rejection_reason IS NULL OR rejection_reason IN (
            'SPAM', 'OFF_TOPIC', 'INACCURATE', 'PERSONAL_DATA', 'OFFENSIVE', 'DUPLICATE', 'OTHER'
        )
    ),
    ADD CONSTRAINT place_reviews_rejection_state CHECK (
        (moderation_status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT place_reviews_rejection_comment_length CHECK (
        rejection_comment IS NULL OR char_length(btrim(rejection_comment)) BETWEEN 3 AND 500
    );

ALTER TABLE lost_pet_reports
    ADD COLUMN rejection_reason varchar(24),
    ADD COLUMN rejection_comment varchar(500);
UPDATE lost_pet_reports SET rejection_reason = 'OTHER' WHERE status = 'REJECTED';
ALTER TABLE lost_pet_reports
    ADD CONSTRAINT lost_pet_reports_rejection_reason_allowed CHECK (
        rejection_reason IS NULL OR rejection_reason IN (
            'SPAM', 'OFF_TOPIC', 'INACCURATE', 'PERSONAL_DATA', 'OFFENSIVE', 'DUPLICATE', 'OTHER'
        )
    ),
    ADD CONSTRAINT lost_pet_reports_rejection_state CHECK (
        (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT lost_pet_reports_rejection_comment_length CHECK (
        rejection_comment IS NULL OR char_length(btrim(rejection_comment)) BETWEEN 3 AND 500
    );

ALTER TABLE community_posts
    ADD COLUMN rejection_reason varchar(24),
    ADD COLUMN rejection_comment varchar(500);
UPDATE community_posts SET rejection_reason = 'OTHER' WHERE status = 'REJECTED';
ALTER TABLE community_posts
    ADD CONSTRAINT community_posts_rejection_reason_allowed CHECK (
        rejection_reason IS NULL OR rejection_reason IN (
            'SPAM', 'OFF_TOPIC', 'INACCURATE', 'PERSONAL_DATA', 'OFFENSIVE', 'DUPLICATE', 'OTHER'
        )
    ),
    ADD CONSTRAINT community_posts_rejection_state CHECK (
        (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT community_posts_rejection_comment_length CHECK (
        rejection_comment IS NULL OR char_length(btrim(rejection_comment)) BETWEEN 3 AND 500
    );

-- Author appeals against a rejection. One appeal per publication; decided by an ADMIN.
CREATE TABLE moderation_appeals (
    id uuid PRIMARY KEY,
    target_type varchar(24) NOT NULL,
    target_id uuid NOT NULL,
    appellant_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    status varchar(16) NOT NULL,
    text varchar(1000) NOT NULL,
    created_at timestamptz NOT NULL,
    decided_by uuid REFERENCES app_users(id),
    decided_at timestamptz,
    decision_note varchar(500),
    CONSTRAINT moderation_appeals_target_type_allowed CHECK (
        target_type IN ('PLACE_SUGGESTION', 'PLACE_REVIEW', 'LOST_PET_REPORT', 'COMMUNITY_POST')
    ),
    CONSTRAINT moderation_appeals_status_allowed CHECK (
        status IN ('SUBMITTED', 'UPHELD', 'OVERTURNED')
    ),
    CONSTRAINT moderation_appeals_text_length CHECK (
        char_length(btrim(text)) BETWEEN 10 AND 1000
    ),
    CONSTRAINT moderation_appeals_decision_note_length CHECK (
        decision_note IS NULL OR char_length(btrim(decision_note)) BETWEEN 3 AND 500
    ),
    CONSTRAINT moderation_appeals_decided_state CHECK (
        (status = 'SUBMITTED') = (decided_at IS NULL)
        AND (decided_by IS NULL) = (decided_at IS NULL)
    ),
    CONSTRAINT moderation_appeals_one_per_target UNIQUE (target_type, target_id)
);

CREATE INDEX moderation_appeals_queue_idx ON moderation_appeals (status, created_at, id);
CREATE INDEX moderation_appeals_appellant_idx ON moderation_appeals (appellant_id, created_at DESC, id DESC);

-- User reports on published user-generated content.
CREATE TABLE content_reports (
    id uuid PRIMARY KEY,
    reporter_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    target_type varchar(24) NOT NULL,
    target_id uuid NOT NULL,
    reason varchar(24) NOT NULL,
    comment varchar(500),
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    resolved_by uuid REFERENCES app_users(id),
    resolved_at timestamptz,
    resolution_note varchar(500),
    CONSTRAINT content_reports_target_type_allowed CHECK (
        target_type IN ('PLACE_REVIEW', 'LOST_PET_REPORT', 'COMMUNITY_POST')
    ),
    CONSTRAINT content_reports_reason_allowed CHECK (
        reason IN ('SPAM', 'OFF_TOPIC', 'INACCURATE', 'PERSONAL_DATA', 'OFFENSIVE', 'OTHER')
    ),
    CONSTRAINT content_reports_status_allowed CHECK (
        status IN ('OPEN', 'RESOLVED', 'DISMISSED')
    ),
    CONSTRAINT content_reports_comment_length CHECK (
        comment IS NULL OR char_length(btrim(comment)) BETWEEN 3 AND 500
    ),
    CONSTRAINT content_reports_other_requires_comment CHECK (reason <> 'OTHER' OR comment IS NOT NULL),
    CONSTRAINT content_reports_resolution_note_length CHECK (
        resolution_note IS NULL OR char_length(btrim(resolution_note)) BETWEEN 3 AND 500
    ),
    CONSTRAINT content_reports_resolved_state CHECK (
        (status = 'OPEN') = (resolved_at IS NULL)
        AND (resolved_by IS NULL) = (resolved_at IS NULL)
    ),
    CONSTRAINT content_reports_one_per_reporter_target UNIQUE (reporter_id, target_type, target_id)
);

CREATE INDEX content_reports_queue_idx ON content_reports (status, created_at, id);

-- Account blocking by administrators (reason required, sessions revoked on block).
ALTER TABLE app_users
    ADD COLUMN blocked_at timestamptz,
    ADD COLUMN blocked_by uuid REFERENCES app_users(id),
    ADD COLUMN block_reason varchar(500);

ALTER TABLE app_users
    ADD CONSTRAINT app_users_block_state CHECK (
        (enabled) = (blocked_at IS NULL)
        AND (blocked_by IS NULL) = (blocked_at IS NULL)
        AND (block_reason IS NULL) = (blocked_at IS NULL)
    ),
    ADD CONSTRAINT app_users_block_reason_length CHECK (
        block_reason IS NULL OR char_length(btrim(block_reason)) BETWEEN 3 AND 500
    );

CREATE INDEX app_users_email_trgm_idx ON app_users USING gin (email gin_trgm_ops);
