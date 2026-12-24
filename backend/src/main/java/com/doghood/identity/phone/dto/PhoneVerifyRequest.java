package com.doghood.identity.phone.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PhoneVerifyRequest(
        @NotBlank @Size(max = 32) String phone,
        @NotBlank @Size(max = 12) String code
) {
}
