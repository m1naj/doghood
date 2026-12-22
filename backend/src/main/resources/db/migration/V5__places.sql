-- Slice 5: places directory, categories, attributes and PostGIS nearby search.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Search anchor for the explicitly demo city only. This is NOT a pilot-city decision.
ALTER TABLE cities
    ADD COLUMN center_lat double precision,
    ADD COLUMN center_lon double precision,
    ADD CONSTRAINT cities_center_pair CHECK ((center_lat IS NULL) = (center_lon IS NULL)),
    ADD CONSTRAINT cities_center_lat_range CHECK (center_lat IS NULL OR center_lat BETWEEN -90 AND 90),
    ADD CONSTRAINT cities_center_lon_range CHECK (center_lon IS NULL OR center_lon BETWEEN -180 AND 180);

UPDATE cities
SET center_lat = 55.751244, center_lon = 37.618423
WHERE id = '11111111-1111-4111-8111-111111111111' AND is_demo = true;

-- Fixed category taxonomy. Categories are not claims about any real business.
CREATE TABLE place_categories (
    id uuid PRIMARY KEY,
    slug varchar(32) NOT NULL UNIQUE,
    name varchar(80) NOT NULL,
    sort_order integer NOT NULL,
    created_at timestamptz NOT NULL
);

INSERT INTO place_categories (id, slug, name, sort_order, created_at) VALUES
    ('c0000000-0000-4000-8000-000000000001', 'park', 'Парки', 10, now()),
    ('c0000000-0000-4000-8000-000000000002', 'dog_area', 'Площадки для выгула', 20, now()),
    ('c0000000-0000-4000-8000-000000000003', 'cafe', 'Кафе и рестораны', 30, now()),
    ('c0000000-0000-4000-8000-000000000004', 'shop', 'Зоомагазины', 40, now()),
    ('c0000000-0000-4000-8000-000000000005', 'hotel', 'Отели', 50, now()),
    ('c0000000-0000-4000-8000-000000000006', 'clinic', 'Ветеринарные клиники', 60, now()),
    ('c0000000-0000-4000-8000-000000000007', 'grooming', 'Груминг', 70, now()),
    ('c0000000-0000-4000-8000-000000000008', 'trainer', 'Кинологи', 80, now()),
    ('c0000000-0000-4000-8000-000000000009', 'boarding', 'Передержки', 90, now());

CREATE TABLE places (
    id uuid PRIMARY KEY,
    city_id uuid NOT NULL REFERENCES cities(id) ON DELETE CASCADE,
    category_id uuid NOT NULL REFERENCES place_categories(id),
    name varchar(160) NOT NULL,
    address varchar(240) NOT NULL,
    lat double precision NOT NULL,
    lon double precision NOT NULL,
    location geography(Point, 4326) GENERATED ALWAYS AS (
        ST_SetSRID(ST_MakePoint(lon, lat), 4326)::geography
    ) STORED,
    description varchar(2000),
    visiting_rules varchar(2000),
    phone varchar(40),
    website varchar(300),
    opening_hours varchar(240),
    source varchar(24) NOT NULL,
    verification_status varchar(24) NOT NULL,
    is_demo boolean NOT NULL DEFAULT false,
    last_verified_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT places_lat_range CHECK (lat BETWEEN -90 AND 90),
    CONSTRAINT places_lon_range CHECK (lon BETWEEN -180 AND 180),
    CONSTRAINT places_source_allowed CHECK (
        source IN ('DEMO_FIXTURE', 'USER_SUGGESTION', 'BUSINESS_OWNER', 'MODERATOR_IMPORT')
    ),
    CONSTRAINT places_status_allowed CHECK (
        verification_status IN (
            'USER_SUBMITTED', 'BUSINESS_CLAIMED', 'MODERATOR_VERIFIED', 'NEEDS_REVIEW', 'REJECTED'
        )
    ),
    -- A card can be called verified only when an actual verification date exists.
    CONSTRAINT places_verified_has_date CHECK (
        (verification_status = 'MODERATOR_VERIFIED') = (last_verified_at IS NOT NULL)
    ),
    CONSTRAINT places_demo_source CHECK (NOT is_demo OR source = 'DEMO_FIXTURE'),
    CONSTRAINT places_demo_not_verified CHECK (NOT is_demo OR verification_status <> 'MODERATOR_VERIFIED')
);

CREATE INDEX places_location_gist_idx ON places USING gist (location);
CREATE INDEX places_city_category_idx ON places (city_id, category_id);
CREATE INDEX places_name_trgm_idx ON places USING gin (name gin_trgm_ops);
CREATE INDEX places_address_trgm_idx ON places USING gin (address gin_trgm_ops);

-- Controlled dog-friendly attributes. Unknown facts are simply absent, never guessed.
CREATE TABLE place_attributes (
    id uuid PRIMARY KEY,
    place_id uuid NOT NULL REFERENCES places(id) ON DELETE CASCADE,
    attribute_key varchar(32) NOT NULL,
    attribute_value varchar(32) NOT NULL,
    source varchar(24) NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT place_attributes_key_allowed CHECK (
        attribute_key IN (
            'DOGS_ALLOWED', 'OFF_LEASH', 'WATER_BOWL', 'TERRACE_ALLOWED',
            'ENTRY_FEE', 'APPOINTMENT_REQUIRED', 'MUZZLE_REQUIRED'
        )
    ),
    CONSTRAINT place_attributes_source_allowed CHECK (
        source IN ('DEMO_FIXTURE', 'MODERATOR', 'BUSINESS_OWNER')
    ),
    CONSTRAINT place_attributes_value_allowed CHECK (
        (attribute_key = 'DOGS_ALLOWED' AND attribute_value IN ('YES', 'NO'))
        OR (attribute_key = 'OFF_LEASH' AND attribute_value IN ('ALLOWED', 'NOT_ALLOWED', 'DESIGNATED_AREA'))
        OR (attribute_key = 'WATER_BOWL' AND attribute_value IN ('YES', 'NO'))
        OR (attribute_key = 'TERRACE_ALLOWED' AND attribute_value IN ('YES', 'NO'))
        OR (attribute_key = 'ENTRY_FEE' AND attribute_value IN ('FREE', 'PAID'))
        OR (attribute_key = 'APPOINTMENT_REQUIRED' AND attribute_value IN ('YES', 'NO'))
        OR (attribute_key = 'MUZZLE_REQUIRED' AND attribute_value IN ('YES', 'NO'))
    ),
    CONSTRAINT place_attributes_place_key_unique UNIQUE (place_id, attribute_key)
);

CREATE INDEX place_attributes_lookup_idx
    ON place_attributes (attribute_key, attribute_value, place_id);
