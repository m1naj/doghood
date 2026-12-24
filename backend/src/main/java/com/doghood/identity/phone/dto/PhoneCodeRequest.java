package com.doghood.identity.phone.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PhoneCodeRequest(
        @NotBlank @Size(max = 32) String phone
) {
}
