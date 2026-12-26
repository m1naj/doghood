package com.doghood.pets.api.dto;

import com.doghood.owner.api.dto.AuthorSummaryResponse;

import java.util.UUID;

/**
 * Card shown to any visitor while the owner has enabled {@code publicProfile}.
 * Notes, exact birth date and private owner identity (account id/email) are
 * never exposed; the optional public author summary links to the owner's
 * public profile and is omitted for hidden/disabled/deleted accounts.
 */
public record PublicDogResponse(
        UUID id,
        String name,
        String breed,
        String sex,
        Integer ageMonths,
        DogPhotoResponse photo,
        AuthorSummaryResponse author
) {
}
