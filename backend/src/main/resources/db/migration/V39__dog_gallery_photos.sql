-- P1-05: private pet photo gallery (images only, no video).
-- Reuses the hardened attachment pipeline (signature detection, antivirus,
-- metadata stripping, private S3 storage, presigned read URLs).

ALTER TABLE attachments DROP CONSTRAINT attachments_purpose_allowed;
ALTER TABLE attachments ADD CONSTRAINT attachments_purpose_allowed CHECK (
    purpose IN ('HEALTH_EVENT', 'PROFILE_PHOTO', 'GALLERY')
);

CREATE TABLE dog_gallery_photos (
    id uuid PRIMARY KEY,
    dog_id uuid NOT NULL REFERENCES dogs(id) ON DELETE CASCADE,
    attachment_id uuid NOT NULL UNIQUE REFERENCES attachments(id) ON DELETE CASCADE,
    caption varchar(300),
    captured_on date NOT NULL,
    created_by uuid REFERENCES app_users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL
);

CREATE INDEX dog_gallery_photos_dog_idx
    ON dog_gallery_photos (dog_id, captured_on DESC, created_at DESC);
