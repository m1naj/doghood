package com.doghood.pets.api.dto;

import jakarta.validation.constraints.NotNull;

public record DogVisibilityRequest(
        @NotNull
        Boolean publicProfile
) {
}
