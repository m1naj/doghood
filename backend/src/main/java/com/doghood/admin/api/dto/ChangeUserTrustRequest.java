package com.doghood.admin.api.dto;

import jakarta.validation.constraints.NotNull;

public record ChangeUserTrustRequest(
        @NotNull Boolean trusted
) {
}
