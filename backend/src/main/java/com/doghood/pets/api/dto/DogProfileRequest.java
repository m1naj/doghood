package com.doghood.pets.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DogProfileRequest(
        @NotBlank
        @Size(max = 80)
        String name,

        @Size(max = 120)
        String breed,

        @PastOrPresent
        LocalDate birthDate,

        @Pattern(regexp = "^(MALE|FEMALE|UNKNOWN)$")
        String sex,

        @Size(max = 1000)
        String notes
) {
}
