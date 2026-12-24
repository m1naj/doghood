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
        boolean publicProfile,
        DogPhotoResponse photo,
        Instant createdAt,
        Instant updatedAt,
        String accessRole
) {
}
