-- Slice 8: city-local community feed with text posts and pre-moderation.

CREATE TABLE community_posts (
    id uuid PRIMARY KEY,
    author_id uuid NOT NULL REFERENCES app_users(id),
    city_id uuid NOT NULL REFERENCES cities(id),
    body varchar(2000) NOT NULL,
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    published_at timestamptz,
    moderated_by uuid REFERENCES app_users(id),
    moderated_at timestamptz,
    CONSTRAINT community_posts_status_allowed CHECK (
        status IN ('NEEDS_REVIEW', 'PUBLISHED', 'REJECTED')
    ),
    CONSTRAINT community_posts_body_length CHECK (
        char_length(btrim(body)) BETWEEN 10 AND 2000
    ),
    CONSTRAINT community_posts_moderation_state CHECK (
        (status = 'NEEDS_REVIEW') = (moderated_at IS NULL)
        AND (moderated_by IS NULL) = (moderated_at IS NULL)
    ),
    CONSTRAINT community_posts_published_state CHECK (
        (status = 'PUBLISHED') = (published_at IS NOT NULL)
    ),
    CONSTRAINT community_posts_published_after_creation CHECK (
        published_at IS NULL OR published_at >= created_at
    )
);

CREATE INDEX community_posts_queue_idx ON community_posts (status, created_at, id);
CREATE INDEX community_posts_feed_idx
    ON community_posts (city_id, status, published_at DESC, id DESC);
CREATE INDEX community_posts_author_idx
    ON community_posts (author_id, created_at DESC, id DESC);

-- Moderation audit accepts community post decisions as well.
ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_action_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_action_allowed CHECK (
    action IN (
        'PLACE_APPROVED', 'PLACE_REJECTED',
        'REVIEW_PUBLISHED', 'REVIEW_REJECTED',
        'LOST_PET_APPROVED', 'LOST_PET_REJECTED',
        'COMMUNITY_POST_PUBLISHED', 'COMMUNITY_POST_REJECTED'
    )
);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_target_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_target_allowed CHECK (
    target_type IN ('PLACE_SUGGESTION', 'PLACE_REVIEW', 'LOST_PET_REPORT', 'COMMUNITY_POST')
);
