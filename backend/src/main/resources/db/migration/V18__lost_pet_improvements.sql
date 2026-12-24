-- P1-4: lost-pet +30-day extension, report photos for found/no-profile dogs
-- and report-photo quarantine support (nullable dog_id + lost_pet_report_id).

ALTER TABLE lost_pet_reports
    ADD COLUMN extended_at timestamptz;

ALTER TABLE lost_pet_reports
    ADD CONSTRAINT lost_pet_reports_extended_published
    CHECK (extended_at IS NULL OR published_at IS NOT NULL);

CREATE TABLE lost_pet_report_photos (
    report_id uuid PRIMARY KEY REFERENCES lost_pet_reports(id) ON DELETE CASCADE,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    storage_key varchar(255) NOT NULL UNIQUE,
    mime_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    antivirus_checked_at timestamptz,
    metadata_stripped boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    CONSTRAINT lost_pet_report_photos_size_positive CHECK (size_bytes > 0),
    CONSTRAINT lost_pet_report_photos_mime_allowed CHECK (
        mime_type IN ('image/jpeg', 'image/png', 'image/webp')
    )
);

CREATE INDEX lost_pet_report_photos_owner_idx
    ON lost_pet_report_photos (owner_id);

ALTER TABLE quarantined_files
    ALTER COLUMN dog_id DROP NOT NULL;

ALTER TABLE quarantined_files
    ADD COLUMN lost_pet_report_id uuid REFERENCES lost_pet_reports(id) ON DELETE CASCADE;

ALTER TABLE quarantined_files
    ADD CONSTRAINT quarantined_files_target_present
    CHECK (dog_id IS NOT NULL OR lost_pet_report_id IS NOT NULL);

CREATE INDEX quarantined_files_report_idx
    ON quarantined_files (lost_pet_report_id);
