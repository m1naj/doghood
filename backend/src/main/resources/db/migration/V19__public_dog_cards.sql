-- P1-5: public dog card discovery, reports on public cards and anti-scraping indexes.

ALTER TABLE content_reports
    DROP CONSTRAINT content_reports_target_type_allowed;

ALTER TABLE content_reports
    ADD CONSTRAINT content_reports_target_type_allowed CHECK (
        target_type IN ('PLACE_REVIEW', 'LOST_PET_REPORT', 'COMMUNITY_POST', 'PUBLIC_DOG_CARD')
    );

CREATE INDEX IF NOT EXISTS owner_profiles_city_idx
    ON owner_profiles (city_id);

CREATE INDEX IF NOT EXISTS dogs_public_profile_owner_idx
    ON dogs (owner_id)
    WHERE public_profile = true;
