-- Slice 7: lost/found pet reports with approximate zone, expiry, status and moderation.

CREATE TABLE lost_pet_reports (
    id uuid PRIMARY KEY,
    author_id uuid NOT NULL REFERENCES app_users(id),
    city_id uuid NOT NULL REFERENCES cities(id),
    dog_id uuid REFERENCES dogs(id) ON DELETE SET NULL,
    report_type varchar(16) NOT NULL,
    pet_name varchar(80),
    description varchar(2000) NOT NULL,
    approximate_area varchar(200) NOT NULL,
    approx_lat double precision,
    approx_lon double precision,
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    published_at timestamptz,
    expires_at timestamptz,
    closed_at timestamptz,
    moderated_by uuid REFERENCES app_users(id),
    moderated_at timestamptz,
    CONSTRAINT lost_pet_reports_type_allowed CHECK (report_type IN ('LOST', 'FOUND')),
    CONSTRAINT lost_pet_reports_status_allowed CHECK (
        status IN ('NEEDS_REVIEW', 'ACTIVE', 'CLOSED', 'REJECTED')
    ),
    CONSTRAINT lost_pet_reports_area_length CHECK (
        char_length(btrim(approximate_area)) BETWEEN 2 AND 200
    ),
    CONSTRAINT lost_pet_reports_description_length CHECK (
        char_length(btrim(description)) BETWEEN 10 AND 2000
    ),
    CONSTRAINT lost_pet_reports_approx_pair CHECK ((approx_lat IS NULL) = (approx_lon IS NULL)),
    CONSTRAINT lost_pet_reports_approx_lat_range CHECK (
        approx_lat IS NULL OR approx_lat BETWEEN -90 AND 90
    ),
    CONSTRAINT lost_pet_reports_approx_lon_range CHECK (
        approx_lon IS NULL OR approx_lon BETWEEN -180 AND 180
    ),
    -- Only a coarse ~1 km grid is stored; exact coordinates must never be persisted.
    CONSTRAINT lost_pet_reports_approx_coarse CHECK (
        approx_lat IS NULL OR (
            abs(approx_lat * 100 - round(approx_lat * 100)) < 0.000001
            AND abs(approx_lon * 100 - round(approx_lon * 100)) < 0.000001
        )
    ),
    CONSTRAINT lost_pet_reports_moderation_state CHECK (
        (status = 'NEEDS_REVIEW') = (moderated_at IS NULL)
        AND (moderated_by IS NULL) = (moderated_at IS NULL)
    ),
    CONSTRAINT lost_pet_reports_active_state CHECK (
        status <> 'ACTIVE' OR (
            published_at IS NOT NULL AND expires_at IS NOT NULL AND expires_at > published_at
        )
    ),
    CONSTRAINT lost_pet_reports_closed_state CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL)),
    CONSTRAINT lost_pet_reports_found_no_dog CHECK (report_type <> 'FOUND' OR dog_id IS NULL)
);

CREATE INDEX lost_pet_reports_queue_idx ON lost_pet_reports (status, created_at, id);
CREATE INDEX lost_pet_reports_feed_idx
    ON lost_pet_reports (city_id, status, expires_at, published_at DESC, id DESC);
CREATE INDEX lost_pet_reports_author_idx
    ON lost_pet_reports (author_id, created_at DESC, id DESC);

-- Moderation audit accepts lost-pet report decisions as well.
ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_action_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_action_allowed CHECK (
    action IN (
        'PLACE_APPROVED', 'PLACE_REJECTED', 'REVIEW_PUBLISHED', 'REVIEW_REJECTED',
        'LOST_PET_APPROVED', 'LOST_PET_REJECTED'
    )
);

ALTER TABLE moderation_actions DROP CONSTRAINT moderation_actions_target_allowed;
ALTER TABLE moderation_actions ADD CONSTRAINT moderation_actions_target_allowed CHECK (
    target_type IN ('PLACE_SUGGESTION', 'PLACE_REVIEW', 'LOST_PET_REPORT')
);
