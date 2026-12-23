package com.doghood.account.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeleteAccountRequest(
        @NotBlank
        @Size(max = 200)
        String password,
        @NotBlank
        @Size(max = 32)
        String confirmation
) {
}
