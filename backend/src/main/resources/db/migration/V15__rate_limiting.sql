-- P0-5: shared fixed-window rate limit buckets (no raw IP/email/user ids stored).

CREATE TABLE rate_limit_buckets (
    bucket_key varchar(128) PRIMARY KEY,
    window_start timestamptz NOT NULL,
    counter integer NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT rate_limit_buckets_counter_positive CHECK (counter >= 1)
);

CREATE INDEX rate_limit_buckets_window_idx
    ON rate_limit_buckets (window_start);
