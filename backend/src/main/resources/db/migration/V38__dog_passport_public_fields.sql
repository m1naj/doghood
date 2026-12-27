-- P1-04: extended pet passport fields and per-field public card visibility.
-- Name stays visible on opt-in cards; every other public field is controlled
-- by an explicit boolean default consistent with the previous card shape
-- (breed/sex/age/photo on, new fields off, contact off).

ALTER TABLE dogs
    ADD COLUMN coat_color varchar(80),
    ADD COLUMN distinctive_features varchar(500),
    ADD COLUMN microchip varchar(64),
    ADD COLUMN public_contact varchar(160),
    ADD COLUMN public_show_breed boolean NOT NULL DEFAULT true,
    ADD COLUMN public_show_sex boolean NOT NULL DEFAULT true,
    ADD COLUMN public_show_age boolean NOT NULL DEFAULT true,
    ADD COLUMN public_show_photo boolean NOT NULL DEFAULT true,
    ADD COLUMN public_show_color boolean NOT NULL DEFAULT false,
    ADD COLUMN public_show_features boolean NOT NULL DEFAULT false,
    ADD COLUMN public_show_contact boolean NOT NULL DEFAULT false;

ALTER TABLE dogs
    ADD CONSTRAINT dogs_public_contact_length CHECK (
        public_contact IS NULL OR char_length(btrim(public_contact)) BETWEEN 2 AND 160
    ),
    ADD CONSTRAINT dogs_microchip_length CHECK (
        microchip IS NULL OR char_length(btrim(microchip)) BETWEEN 2 AND 64
    );
