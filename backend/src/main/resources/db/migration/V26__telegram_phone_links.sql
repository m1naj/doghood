-- P2-7: Telegram bot phone verification (free contact-sharing flow).
-- Only a SHA-256 hash of the one-time deep-link token is stored; no phone
-- number or Telegram profile data beyond numeric Telegram ids is kept here.

CREATE TABLE telegram_phone_links (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    token_hash varchar(64) NOT NULL UNIQUE,
    status varchar(16) NOT NULL,
    telegram_user_id bigint,
    chat_id bigint,
    failure_code varchar(32),
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    consumed_at timestamptz,
    CONSTRAINT telegram_phone_links_status_allowed CHECK (
        status IN ('PENDING', 'CONSUMED', 'FAILED', 'CANCELLED')
    ),
    CONSTRAINT telegram_phone_links_failure_code_allowed CHECK (
        failure_code IS NULL
        OR failure_code IN ('phone_already_used', 'invalid_phone', 'invalid_contact')
    ),
    CONSTRAINT telegram_phone_links_state CHECK (
        (
            status = 'PENDING'
            AND consumed_at IS NULL
            AND failure_code IS NULL
        )
        OR (
            status = 'CONSUMED'
            AND consumed_at IS NOT NULL
            AND failure_code IS NULL
        )
        OR (
            status = 'FAILED'
            AND consumed_at IS NOT NULL
            AND failure_code IS NOT NULL
        )
        OR (
            status = 'CANCELLED'
            AND consumed_at IS NOT NULL
            AND failure_code IS NULL
        )
    ),
    CONSTRAINT telegram_phone_links_expiry CHECK (expires_at > created_at)
);

CREATE INDEX telegram_phone_links_user_idx
    ON telegram_phone_links (user_id, created_at DESC, id DESC);
CREATE INDEX telegram_phone_links_telegram_idx
    ON telegram_phone_links (telegram_user_id, status)
    WHERE telegram_user_id IS NOT NULL;
