-- Slice 6: place suggestions, reviews and moderation audit.

-- Operational role for moderation access. Roles are not self-assignable through the API.
ALTER TABLE app_users
    ADD COLUMN role varchar(16) NOT NULL DEFAULT 'USER',
    ADD CONSTRAINT app_users_role_allowed CHECK (role IN ('USER', 'MODERATOR', 'ADMIN'));

CREATE TABLE place_suggestions (
    id uuid PRIMARY KEY,
    place_id uuid NOT NULL UNIQUE REFERENCES places(id) ON DELETE CASCADE,
    suggested_by uuid NOT NULL REFERENCES app_users(id),
    status varchar(16) NOT NULL,
    moderated_by uuid REFERENCES app_users(id),
    moderated_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT place_suggestions_status_allowed CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT place_suggestions_moderation_state CHECK (
        (status = 'PENDING') = (moderated_at IS NULL)
        AND (moderated_by IS NULL) = (moderated_at IS NULL)
    )
);

CREATE INDEX place_suggestions_queue_idx ON place_suggestions (status, created_at, id);
CREATE INDEX place_suggestions_author_idx ON place_suggestions (suggested_by, created_at DESC);

CREATE TABLE place_reviews (
    id uuid PRIMARY KEY,
    place_id uuid NOT NULL REFERENCES places(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES app_users(id),
    rating integer NOT NULL,
    text varchar(2000) NOT NULL,
    moderation_status varchar(16) NOT NULL,
    moderated_by uuid REFERENCES app_users(id),
    moderated_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT place_reviews_one_per_user UNIQUE (place_id, user_id),
    CONSTRAINT place_reviews_rating_range CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT place_reviews_status_allowed CHECK (
        moderation_status IN ('NEEDS_REVIEW', 'PUBLISHED', 'REJECTED')
    ),
    CONSTRAINT place_reviews_moderation_state CHECK (
        (moderation_status = 'NEEDS_REVIEW') = (moderated_at IS NULL)
        AND (moderated_by IS NULL) = (moderated_at IS NULL)
    )
);

CREATE INDEX place_reviews_public_idx ON place_reviews (place_id, moderation_status, created_at DESC, id DESC);
CREATE INDEX place_reviews_queue_idx ON place_reviews (moderation_status, created_at, id);

CREATE TABLE moderation_actions (
    id uuid PRIMARY KEY,
    moderator_id uuid NOT NULL REFERENCES app_users(id),
    action varchar(32) NOT NULL,
    target_type varchar(24) NOT NULL,
    target_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT moderation_actions_action_allowed CHECK (
        action IN ('PLACE_APPROVED', 'PLACE_REJECTED', 'REVIEW_PUBLISHED', 'REVIEW_REJECTED')
    ),
    CONSTRAINT moderation_actions_target_allowed CHECK (
        target_type IN ('PLACE_SUGGESTION', 'PLACE_REVIEW')
    )
);

CREATE INDEX moderation_actions_recent_idx ON moderation_actions (created_at DESC, id);
CREATE INDEX moderation_actions_target_idx ON moderation_actions (target_type, target_id);
