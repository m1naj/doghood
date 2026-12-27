package com.doghood.pets.api.dto;

import java.time.Instant;
import java.util.UUID;

public record DogResponse(
        UUID id,
        String name,
        String breed,
        java.time.LocalDate birthDate,
        String sex,
        String notes,
        String coatColor,
        String distinctiveFeatures,
        String microchip,
        String publicContact,
        boolean showBreed,
        boolean showSex,
        boolean showAge,
        boolean showPhoto,
        boolean showColor,
        boolean showFeatures,
        boolean showContact,
        boolean publicProfile,
        DogPhotoResponse photo,
        Instant createdAt,
        Instant updatedAt,
        String accessRole
) {
}
