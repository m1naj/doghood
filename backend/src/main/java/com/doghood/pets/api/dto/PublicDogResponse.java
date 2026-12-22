package com.doghood.pets.api.dto;

import java.util.UUID;

/**
 * Card shown to other authenticated users, but only while the owner has enabled
 * {@code publicProfile}. Notes, exact birth date and owner identity are never exposed.
 */
public record PublicDogResponse(
        UUID id,
        String name,
        String breed,
        String sex,
        Integer ageMonths,
        DogPhotoResponse photo
) {
}
