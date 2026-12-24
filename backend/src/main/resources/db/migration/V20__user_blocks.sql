-- P2-1: user-level blocking in the city community feed.

CREATE TABLE user_blocks (
    id uuid PRIMARY KEY,
    blocker_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    blocked_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    target_type varchar(32) NOT NULL,
    target_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT user_blocks_not_self CHECK (blocker_id <> blocked_id),
    CONSTRAINT user_blocks_target_type_allowed CHECK (target_type IN ('COMMUNITY_POST'))
);

CREATE UNIQUE INDEX user_blocks_blocker_blocked_idx
    ON user_blocks (blocker_id, blocked_id);
CREATE INDEX user_blocks_blocker_created_idx
    ON user_blocks (blocker_id, created_at DESC, id DESC);
CREATE INDEX user_blocks_blocked_idx
    ON user_blocks (blocked_id);
