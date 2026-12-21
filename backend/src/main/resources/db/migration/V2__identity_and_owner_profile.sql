CREATE TABLE app_users (
    id uuid PRIMARY KEY,
    email varchar(320) NOT NULL,
    password_hash varchar(100) NOT NULL,
    created_at timestamptz NOT NULL,
    enabled boolean NOT NULL
);

CREATE UNIQUE INDEX app_users_email_lower_idx ON app_users (lower(email));

CREATE TABLE auth_sessions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    token_hash varchar(64) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);

CREATE INDEX auth_sessions_user_active_idx ON auth_sessions (user_id) WHERE revoked_at IS NULL;

CREATE TABLE cities (
    id uuid PRIMARY KEY,
    name varchar(120) NOT NULL,
    country_code varchar(2) NOT NULL,
    time_zone varchar(64) NOT NULL,
    is_demo boolean NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE TABLE owner_profiles (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL UNIQUE REFERENCES app_users(id) ON DELETE CASCADE,
    city_id uuid REFERENCES cities(id),
    locale varchar(8) NOT NULL DEFAULT 'ru',
    onboarding_completed_at timestamptz,
    created_at timestamptz NOT NULL
);

-- Explicit demo fixture. It is not a real, verified pilot location.
INSERT INTO cities (id, name, country_code, time_zone, is_demo, created_at)
VALUES ('11111111-1111-4111-8111-111111111111', 'Демо-город', 'RU', 'Europe/Moscow', true, now())
ON CONFLICT (id) DO NOTHING;
