package com.doghood.owner.api.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ChangeCityRequest(
        @NotNull
        UUID cityId
) {
}
