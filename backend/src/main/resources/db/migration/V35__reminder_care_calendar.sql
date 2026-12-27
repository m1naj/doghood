-- P1 care calendar and shared care: reminder category, free-form details and
-- an optional household assignee. Existing rows remain valid with defaults.

ALTER TABLE reminders
    ADD COLUMN category varchar(24) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN details varchar(500),
    ADD COLUMN assignee_user_id uuid REFERENCES app_users(id) ON DELETE SET NULL;

ALTER TABLE reminders
    ADD CONSTRAINT reminders_category_allowed CHECK (
        category IN ('CARE', 'VACCINATION', 'TREATMENT', 'MEDICATION', 'GROOMING', 'WALK', 'FEEDING', 'OTHER')
    ),
    ADD CONSTRAINT reminders_details_length CHECK (
        details IS NULL OR char_length(btrim(details)) BETWEEN 1 AND 500
    );

CREATE INDEX reminders_assignee_idx ON reminders (assignee_user_id) WHERE assignee_user_id IS NOT NULL;
