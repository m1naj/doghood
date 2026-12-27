-- P0 lost/found completion: an incident time and an explicit contact for the
-- active publication. Legacy rows keep NULLs; new API requests require both.

ALTER TABLE lost_pet_reports
    ADD COLUMN event_at timestamptz,
    ADD COLUMN contact varchar(160);

ALTER TABLE lost_pet_reports
    ADD CONSTRAINT lost_pet_reports_contact_length CHECK (
        contact IS NULL OR char_length(btrim(contact)) BETWEEN 2 AND 160
    );
