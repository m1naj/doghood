-- P0-1: email confirmation for new accounts and transactional email outbox.

ALTER TABLE app_users
    ADD COLUMN email_verified_at timestamptz;

CREATE TABLE email_verification_tokens (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    token_hash varchar(64) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    CONSTRAINT email_verification_tokens_expiry CHECK (expires_at > created_at)
);

CREATE INDEX email_verification_tokens_user_idx
    ON email_verification_tokens (user_id, created_at DESC);

CREATE TABLE email_outbox (
    id uuid PRIMARY KEY,
    recipient_email varchar(320) NOT NULL,
    subject varchar(200) NOT NULL,
    body_text varchar(4000),
    attempts integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    last_attempt_at timestamptz,
    sent_at timestamptz,
    CONSTRAINT email_outbox_attempts_nonnegative CHECK (attempts >= 0),
    CONSTRAINT email_outbox_attempts_match CHECK ((attempts = 0) = (last_attempt_at IS NULL)),
    CONSTRAINT email_outbox_sent_state CHECK (sent_at IS NULL OR body_text IS NULL)
);

CREATE INDEX email_outbox_pending_idx
    ON email_outbox (created_at, id)
    WHERE sent_at IS NULL;
