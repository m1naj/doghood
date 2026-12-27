package com.doghood.pets.api.dto;

import jakarta.validation.constraints.Size;

/**
 * Partial update of the private passport extension and public card field
 * visibility. Strings are trimmed; an omitted/null string keeps its current
 * value and a blank string clears it. Boolean fields left null keep their
 * current value.
 */
public record DogPassportRequest(
        @Size(max = 80)
        String coatColor,

        @Size(max = 500)
        String distinctiveFeatures,

        @Size(max = 64)
        String microchip,

        @Size(max = 160)
        String publicContact,

        Boolean showBreed,
        Boolean showSex,
        Boolean showAge,
        Boolean showPhoto,
        Boolean showColor,
        Boolean showFeatures,
        Boolean showContact
) {
}
