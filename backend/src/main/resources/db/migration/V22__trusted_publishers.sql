-- P2-3: trusted publishers, optional phone verification (test email delivery)
-- and auto-publication of trusted content without moderator decisions.

ALTER TABLE app_users
    ADD COLUMN phone_e164 varchar(20),
    ADD COLUMN phone_verified_at timestamptz,
    ADD COLUMN trusted_publisher boolean NOT NULL DEFAULT false,
    ADD COLUMN trusted_source varchar(16),
    ADD COLUMN trusted_at timestamptz,
    ADD COLUMN trusted_by uuid REFERENCES app_users(id),
    ADD CONSTRAINT app_users_phone_e164_format CHECK (
        phone_e164 IS NULL OR phone_e164 ~ '^\+[1-9][0-9]{9,14}$'
    ),
    ADD CONSTRAINT app_users_phone_verified_state CHECK (
        phone_verified_at IS NULL OR phone_e164 IS NOT NULL
    ),
    ADD CONSTRAINT app_users_trusted_source_allowed CHECK (
        trusted_source IS NULL OR trusted_source IN ('MANUAL', 'PHONE_EMAIL')
    ),
    ADD CONSTRAINT app_users_trusted_state CHECK (
        (
            trusted_publisher = false
            AND trusted_source IS NULL
            AND trusted_at IS NULL
            AND trusted_by IS NULL
        )
        OR (
            trusted_publisher = true
            AND trusted_at IS NOT NULL
            AND (
                (trusted_source = 'MANUAL' AND trusted_by IS NOT NULL)
                OR (trusted_source = 'PHONE_EMAIL' AND trusted_by IS NULL)
            )
        )
    );

CREATE UNIQUE INDEX app_users_phone_verified_unique_idx
    ON app_users (phone_e164)
    WHERE phone_verified_at IS NOT NULL;

CREATE TABLE phone_verification_codes (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    phone_e164 varchar(20) NOT NULL,
    code_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    used_at timestamptz,
    created_at timestamptz NOT NULL,
    CONSTRAINT phone_verification_codes_phone_format CHECK (
        phone_e164 ~ '^\+[1-9][0-9]{9,14}$'
    ),
    CONSTRAINT phone_verification_codes_attempts_range CHECK (attempts BETWEEN 0 AND 5),
    CONSTRAINT phone_verification_codes_expiry CHECK (expires_at > created_at)
);

CREATE INDEX phone_verification_codes_user_idx
    ON phone_verification_codes (user_id, created_at DESC, id DESC);

-- Trusted publications are published without a moderator decision.
ALTER TABLE community_posts
    ADD COLUMN auto_published boolean NOT NULL DEFAULT false;
ALTER TABLE community_posts DROP CONSTRAINT community_posts_moderation_state;
ALTER TABLE community_posts ADD CONSTRAINT community_posts_moderation_state CHECK (
    (
        status = 'NEEDS_REVIEW'
        AND moderated_at IS NULL
        AND moderated_by IS NULL
        AND auto_published = false
    )
    OR (
        status = 'PUBLISHED'
        AND published_at IS NOT NULL
        AND (
            (auto_published = true AND moderated_at IS NULL AND moderated_by IS NULL)
            OR (auto_published = false AND moderated_at IS NOT NULL AND moderated_by IS NOT NULL)
        )
    )
    OR (
        status = 'REJECTED'
        AND published_at IS NULL
        AND auto_published = false
        AND moderated_at IS NOT NULL
        AND moderated_by IS NOT NULL
    )
);

ALTER TABLE lost_pet_reports
    ADD COLUMN auto_published boolean NOT NULL DEFAULT false;
ALTER TABLE lost_pet_reports DROP CONSTRAINT lost_pet_reports_moderation_state;
ALTER TABLE lost_pet_reports ADD CONSTRAINT lost_pet_reports_moderation_state CHECK (
    (
        status = 'NEEDS_REVIEW'
        AND moderated_at IS NULL
        AND moderated_by IS NULL
        AND auto_published = false
    )
    OR (
        status IN ('ACTIVE', 'CLOSED')
        AND published_at IS NOT NULL
        AND expires_at IS NOT NULL
        AND (
            (auto_published = true AND moderated_at IS NULL AND moderated_by IS NULL)
            OR (auto_published = false AND moderated_at IS NOT NULL AND moderated_by IS NOT NULL)
        )
    )
    OR (
        status = 'REJECTED'
        AND published_at IS NULL
        AND expires_at IS NULL
        AND auto_published = false
        AND moderated_at IS NOT NULL
        AND moderated_by IS NOT NULL
    )
);

ALTER TABLE place_reviews
    ADD COLUMN auto_published boolean NOT NULL DEFAULT false;
ALTER TABLE place_reviews DROP CONSTRAINT place_reviews_moderation_state;
ALTER TABLE place_reviews ADD CONSTRAINT place_reviews_moderation_state CHECK (
    (
        moderation_status = 'NEEDS_REVIEW'
        AND moderated_at IS NULL
        AND moderated_by IS NULL
        AND auto_published = false
    )
    OR (
        moderation_status = 'PUBLISHED'
        AND (
            (auto_published = true AND moderated_at IS NULL AND moderated_by IS NULL)
            OR (auto_published = false AND moderated_at IS NOT NULL AND moderated_by IS NOT NULL)
        )
    )
    OR (
        moderation_status = 'REJECTED'
        AND auto_published = false
        AND moderated_at IS NOT NULL
        AND moderated_by IS NOT NULL
    )
);

ALTER TABLE place_suggestions
    ADD COLUMN auto_published boolean NOT NULL DEFAULT false;
ALTER TABLE place_suggestions DROP CONSTRAINT place_suggestions_moderation_state;
ALTER TABLE place_suggestions ADD CONSTRAINT place_suggestions_moderation_state CHECK (
    (
        status = 'PENDING'
        AND moderated_at IS NULL
        AND moderated_by IS NULL
        AND auto_published = false
    )
    OR (
        status = 'APPROVED'
        AND (
            (auto_published = true AND moderated_at IS NULL AND moderated_by IS NULL)
            OR (auto_published = false AND moderated_at IS NOT NULL AND moderated_by IS NOT NULL)
        )
    )
    OR (
        status = 'REJECTED'
        AND auto_published = false
        AND moderated_at IS NOT NULL
        AND moderated_by IS NOT NULL
    )
);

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
        'USER_TRUST_GRANTED', 'USER_TRUST_REVOKED',
        'REPORT_RESOLVED', 'REPORT_DISMISSED',
        'QUARANTINE_PURGED', 'ACCOUNT_DELETED'
    )
);
