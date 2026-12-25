-- P2-5: reactions on published community posts and comments.

CREATE TABLE community_reactions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    target_type varchar(24) NOT NULL,
    target_id uuid NOT NULL,
    reaction varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT community_reactions_target_type_allowed CHECK (
        target_type IN ('COMMUNITY_POST', 'COMMUNITY_COMMENT')
    ),
    CONSTRAINT community_reactions_reaction_allowed CHECK (
        reaction IN ('SUPPORT', 'PAW')
    ),
    CONSTRAINT community_reactions_user_target_unique UNIQUE (user_id, target_type, target_id)
);

CREATE INDEX community_reactions_target_idx
    ON community_reactions (target_type, target_id);
CREATE INDEX community_reactions_user_idx
    ON community_reactions (user_id, created_at DESC, id DESC);
