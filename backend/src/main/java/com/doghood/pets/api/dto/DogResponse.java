package com.doghood.pets.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record DogResponse(
        UUID id,
        String name,
        String breed,
        LocalDate birthDate,
        String sex,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
}
