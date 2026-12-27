-- P1-02: structured vet visit details and vaccination schedule fields.
-- Type-specific fields are rejected for other event types by the service and
-- enforced by checks; legacy rows keep NULLs.

ALTER TABLE health_events
    ADD COLUMN clinic_name varchar(160),
    ADD COLUMN vet_name varchar(160),
    ADD COLUMN visit_reason varchar(300),
    ADD COLUMN recommendations varchar(2000),
    ADD COLUMN cost_rub numeric(10, 2),
    ADD COLUMN vaccine_name varchar(160),
    ADD COLUMN next_due_date date;

ALTER TABLE health_events
    ADD CONSTRAINT health_events_visit_fields_type CHECK (
        (
            clinic_name IS NULL AND vet_name IS NULL AND visit_reason IS NULL
            AND recommendations IS NULL AND cost_rub IS NULL
        ) OR event_type = 'VISIT'
    ),
    ADD CONSTRAINT health_events_vaccine_fields_type CHECK (
        (vaccine_name IS NULL AND next_due_date IS NULL) OR event_type = 'VACCINATION'
    ),
    ADD CONSTRAINT health_events_cost_non_negative CHECK (cost_rub IS NULL OR cost_rub >= 0),
    ADD CONSTRAINT health_events_next_due_after_event CHECK (
        next_due_date IS NULL OR next_due_date >= event_date
    );
