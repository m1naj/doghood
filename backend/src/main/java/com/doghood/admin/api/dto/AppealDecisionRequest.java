package com.doghood.admin.api.dto;

import jakarta.validation.constraints.Size;

public record AppealDecisionRequest(
        @Size(max = 500)
        String note
) {
}
