-- P3-2: ADMIN-only import of real place candidates for the pilot city.
-- Source attribution is kept on both the pending suggestion and its place row;
-- imported rows always start as PENDING suggestions + hidden NEEDS_REVIEW
-- places and go through the existing manual moderation queue. Existing rows
-- keep NULLs: only imported rows carry import source metadata.

ALTER TABLE places
    ADD COLUMN source_name varchar(160),
    ADD COLUMN source_reference varchar(500);

ALTER TABLE places
    ADD CONSTRAINT places_source_attribution_pair CHECK (
        (source_name IS NULL) = (source_reference IS NULL)
    ),
    ADD CONSTRAINT places_source_name_length CHECK (
        source_name IS NULL OR char_length(btrim(source_name)) BETWEEN 1 AND 160
    ),
    ADD CONSTRAINT places_source_reference_length CHECK (
        source_reference IS NULL OR char_length(btrim(source_reference)) BETWEEN 1 AND 500
    );

ALTER TABLE place_suggestions
    ADD COLUMN source_name varchar(160),
    ADD COLUMN source_reference varchar(500),
    ADD COLUMN imported_at timestamptz;

ALTER TABLE place_suggestions
    ADD CONSTRAINT place_suggestions_source_attribution_pair CHECK (
        (source_name IS NULL) = (source_reference IS NULL)
    ),
    ADD CONSTRAINT place_suggestions_import_state CHECK (
        (imported_at IS NULL) = (source_reference IS NULL)
    ),
    ADD CONSTRAINT place_suggestions_source_name_length CHECK (
        source_name IS NULL OR char_length(btrim(source_name)) BETWEEN 1 AND 160
    ),
    ADD CONSTRAINT place_suggestions_source_reference_length CHECK (
        source_reference IS NULL OR char_length(btrim(source_reference)) BETWEEN 1 AND 500
    );
