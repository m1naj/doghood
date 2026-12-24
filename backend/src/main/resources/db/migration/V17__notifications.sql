-- P1-3: notification preferences, Web Push subscriptions/outbox and reminder due marker.

CREATE TABLE notification_preferences (
    user_id uuid PRIMARY KEY REFERENCES app_users(id) ON DELETE CASCADE,
    reminders_email boolean NOT NULL,
    reminders_push boolean NOT NULL,
    lost_pets_email boolean NOT NULL,
    lost_pets_push boolean NOT NULL,
    moderation_email boolean NOT NULL,
    moderation_push boolean NOT NULL,
    community_email boolean NOT NULL,
    community_push boolean NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE TABLE push_subscriptions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    endpoint varchar(2048) NOT NULL UNIQUE,
    p256dh varchar(255) NOT NULL,
    auth varchar(255) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX push_subscriptions_user_idx
    ON push_subscriptions (user_id);

CREATE TABLE push_outbox (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    subscription_id uuid NOT NULL REFERENCES push_subscriptions(id) ON DELETE CASCADE,
    payload varchar(4000) NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT push_outbox_attempts_valid CHECK (attempts >= 0)
);

CREATE INDEX push_outbox_pending_idx
    ON push_outbox (next_attempt_at, created_at);

ALTER TABLE reminders
    ADD COLUMN last_notified_due_at timestamptz;
