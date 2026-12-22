CREATE TABLE attachments (
    id uuid PRIMARY KEY,
    dog_id uuid NOT NULL REFERENCES dogs(id) ON DELETE CASCADE,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    storage_key varchar(255) NOT NULL UNIQUE,
    mime_type varchar(100) NOT NULL,
    size_bytes bigint NOT NULL,
    purpose varchar(24) NOT NULL,
    visibility varchar(16) NOT NULL DEFAULT 'PRIVATE',
    created_at timestamptz NOT NULL,
    CONSTRAINT attachments_size_positive CHECK (size_bytes > 0),
    CONSTRAINT attachments_visibility_private CHECK (visibility = 'PRIVATE'),
    CONSTRAINT attachments_purpose_allowed CHECK (
        purpose IN ('HEALTH_EVENT', 'PROFILE_PHOTO')
    ),
    CONSTRAINT attachments_mime_allowed CHECK (
        mime_type IN ('image/jpeg', 'image/png', 'image/webp', 'application/pdf')
    )
);

CREATE INDEX attachments_dog_idx ON attachments (dog_id);
CREATE INDEX attachments_owner_idx ON attachments (owner_id);

-- Dog profile photos are optional and stored privately; access is only via
-- short-lived signed URLs issued after the backend checks visibility.
ALTER TABLE dogs
    ADD COLUMN photo_attachment_id uuid REFERENCES attachments(id) ON DELETE SET NULL;

CREATE TABLE health_events (
    id uuid PRIMARY KEY,
    dog_id uuid NOT NULL REFERENCES dogs(id) ON DELETE CASCADE,
    event_type varchar(24) NOT NULL,
    event_date date NOT NULL,
    notes varchar(2000),
    weight_grams integer,
    attachment_id uuid REFERENCES attachments(id) ON DELETE SET NULL,
    created_by uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL,
    CONSTRAINT health_events_type_allowed CHECK (
        event_type IN ('VACCINATION', 'TREATMENT', 'VISIT', 'PROCEDURE', 'WEIGHT', 'NOTE')
    ),
    CONSTRAINT health_events_weight_range CHECK (
        weight_grams IS NULL OR (weight_grams >= 100 AND weight_grams <= 200000)
    ),
    CONSTRAINT health_events_weight_matches_type CHECK (
        (event_type = 'WEIGHT') = (weight_grams IS NOT NULL)
    )
);

CREATE INDEX health_events_dog_date_idx
    ON health_events (dog_id, event_date DESC, created_at DESC);
CREATE UNIQUE INDEX health_events_attachment_unique_idx
    ON health_events (attachment_id)
    WHERE attachment_id IS NOT NULL;

CREATE TABLE reminders (
    id uuid PRIMARY KEY,
    dog_id uuid NOT NULL REFERENCES dogs(id) ON DELETE CASCADE,
    title varchar(120) NOT NULL,
    due_at timestamptz NOT NULL,
    time_zone varchar(64) NOT NULL,
    recurrence varchar(16) NOT NULL,
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT reminders_recurrence_allowed CHECK (
        recurrence IN ('NONE', 'DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')
    ),
    CONSTRAINT reminders_status_allowed CHECK (status IN ('ACTIVE', 'COMPLETED'))
);

CREATE INDEX reminders_dog_due_idx ON reminders (dog_id, due_at ASC, created_at ASC);

CREATE TABLE reminder_completions (
    id uuid PRIMARY KEY,
    reminder_id uuid NOT NULL REFERENCES reminders(id) ON DELETE CASCADE,
    due_at timestamptz NOT NULL,
    completed_at timestamptz NOT NULL,
    completed_by uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    next_due_at timestamptz
);

CREATE INDEX reminder_completions_reminder_idx
    ON reminder_completions (reminder_id, completed_at DESC);
