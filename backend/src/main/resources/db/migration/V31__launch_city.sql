-- P3-1: pin Novosibirsk as the pilot launch city (decision #1) without
-- changing the existing featured-city ordering or test-city behavior.

ALTER TABLE cities
    ADD COLUMN is_launch_city boolean NOT NULL DEFAULT false;

UPDATE cities
SET is_launch_city = true
WHERE id = 'ff927158-43a8-50eb-8d04-f3b21d98f67b'
  AND name = 'Новосибирск';

CREATE UNIQUE INDEX cities_launch_city_idx
    ON cities (is_launch_city)
    WHERE is_launch_city;
