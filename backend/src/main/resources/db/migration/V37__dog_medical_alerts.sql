-- P1-03: structured allergy and contraindication list for a dog.

CREATE TABLE dog_medical_alerts (
    id uuid PRIMARY KEY,
    dog_id uuid NOT NULL REFERENCES dogs(id) ON DELETE CASCADE,
    kind varchar(24) NOT NULL,
    title varchar(160) NOT NULL,
    details varchar(1000),
    severity varchar(16) NOT NULL DEFAULT 'UNKNOWN',
    created_by uuid NOT NULL REFERENCES app_users(id),
    created_at timestamptz NOT NULL,
    CONSTRAINT dog_medical_alerts_kind_allowed CHECK (kind IN ('ALLERGY', 'CONTRAINDICATION')),
    CONSTRAINT dog_medical_alerts_severity_allowed CHECK (
        severity IN ('MILD', 'MODERATE', 'SEVERE', 'UNKNOWN')
    ),
    CONSTRAINT dog_medical_alerts_title_length CHECK (
        char_length(btrim(title)) BETWEEN 2 AND 160
    ),
    CONSTRAINT dog_medical_alerts_details_length CHECK (
        details IS NULL OR char_length(btrim(details)) BETWEEN 1 AND 1000
    )
);

CREATE INDEX dog_medical_alerts_dog_idx ON dog_medical_alerts (dog_id, created_at DESC, id DESC);
