package com.doghood.pets.api.dto;

import com.doghood.owner.api.dto.AuthorSummaryResponse;

import java.util.UUID;

/**
 * Card shown to any visitor while the owner has enabled {@code publicProfile}.
 * Notes, exact birth date, microchip and private owner identity (account
 * id/email) are never exposed. Every optional field is omitted (null) unless
 * the owner enabled its explicit public visibility toggle; the public author
 * summary is omitted for hidden/disabled/deleted accounts.
 */
public record PublicDogResponse(
        UUID id,
        String name,
        String breed,
        String sex,
        Integer ageMonths,
        String coatColor,
        String distinctiveFeatures,
        String contact,
        DogPhotoResponse photo,
        AuthorSummaryResponse author
) {
}
