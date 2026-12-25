-- P2-8: photos attached to community posts (private storage, AV scan,
-- EXIF/GPS stripping, quarantine support and cascade cleanup).

CREATE TABLE community_post_photos (
    id uuid PRIMARY KEY,
    post_id uuid NOT NULL REFERENCES community_posts(id) ON DELETE CASCADE,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    storage_key varchar(255) NOT NULL UNIQUE,
    mime_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    antivirus_checked_at timestamptz,
    metadata_stripped boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    CONSTRAINT community_post_photos_size_positive CHECK (size_bytes > 0),
    CONSTRAINT community_post_photos_mime_allowed CHECK (
        mime_type IN ('image/jpeg', 'image/png', 'image/webp')
    )
);

CREATE INDEX community_post_photos_post_idx
    ON community_post_photos (post_id, created_at ASC, id ASC);
CREATE INDEX community_post_photos_owner_idx
    ON community_post_photos (owner_id);

-- Infected community photo uploads are quarantined against their post so
-- moderators/admins can purge them and post deletion cascades cleanly.
ALTER TABLE quarantined_files
    ADD COLUMN community_post_id uuid REFERENCES community_posts(id) ON DELETE CASCADE;

ALTER TABLE quarantined_files
    DROP CONSTRAINT quarantined_files_target_present;

ALTER TABLE quarantined_files
    ADD CONSTRAINT quarantined_files_target_present
    CHECK (dog_id IS NOT NULL OR lost_pet_report_id IS NOT NULL OR community_post_id IS NOT NULL);

CREATE INDEX quarantined_files_community_post_idx
    ON quarantined_files (community_post_id);
