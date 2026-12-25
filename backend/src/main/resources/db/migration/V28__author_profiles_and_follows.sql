-- P2-9: public author profiles, profile avatars, follows and profile
-- quarantine support.

ALTER TABLE owner_profiles
    ADD COLUMN username varchar(30),
    ADD COLUMN display_name varchar(80),
    ADD COLUMN bio varchar(300),
    ADD COLUMN profile_updated_at timestamptz;

UPDATE owner_profiles
SET username = 'user_' || substr(replace(user_id::text, '-', ''), 1, 12)
WHERE username IS NULL;

ALTER TABLE owner_profiles
    ALTER COLUMN username SET NOT NULL;

ALTER TABLE owner_profiles
    ADD CONSTRAINT owner_profiles_username_key UNIQUE (username);

ALTER TABLE owner_profiles
    ADD CONSTRAINT owner_profiles_username_format CHECK (
        username ~ '^[a-z0-9][a-z0-9._]{1,28}[a-z0-9]$'
    );

ALTER TABLE owner_profiles
    ADD CONSTRAINT owner_profiles_display_name_length CHECK (
        display_name IS NULL OR char_length(btrim(display_name)) BETWEEN 1 AND 80
    );

ALTER TABLE owner_profiles
    ADD CONSTRAINT owner_profiles_bio_length CHECK (
        bio IS NULL OR char_length(btrim(bio)) BETWEEN 1 AND 300
    );

CREATE TABLE profile_avatars (
    user_id uuid PRIMARY KEY REFERENCES app_users(id) ON DELETE CASCADE,
    storage_key varchar(255) NOT NULL UNIQUE,
    mime_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    antivirus_checked_at timestamptz,
    metadata_stripped boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    CONSTRAINT profile_avatars_size_positive CHECK (size_bytes > 0),
    CONSTRAINT profile_avatars_mime_allowed CHECK (
        mime_type IN ('image/jpeg', 'image/png', 'image/webp')
    )
);

CREATE TABLE author_follows (
    id uuid PRIMARY KEY,
    follower_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    followee_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL,
    CONSTRAINT author_follows_not_self CHECK (follower_id <> followee_id),
    CONSTRAINT author_follows_pair_key UNIQUE (follower_id, followee_id)
);

CREATE INDEX author_follows_followee_idx
    ON author_follows (followee_id, created_at DESC, follower_id);

-- Infected avatar uploads are quarantined against the account without
-- inventing a dog/report/post target.
ALTER TABLE quarantined_files
    ADD COLUMN avatar_user_id uuid REFERENCES app_users(id) ON DELETE CASCADE;

ALTER TABLE quarantined_files
    DROP CONSTRAINT quarantined_files_target_present;

ALTER TABLE quarantined_files
    ADD CONSTRAINT quarantined_files_target_present CHECK (
        dog_id IS NOT NULL
        OR lost_pet_report_id IS NOT NULL
        OR community_post_id IS NOT NULL
        OR avatar_user_id IS NOT NULL
    );

CREATE INDEX quarantined_files_avatar_user_idx
    ON quarantined_files (avatar_user_id);
