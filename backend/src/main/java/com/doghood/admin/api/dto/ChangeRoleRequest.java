package com.doghood.admin.api.dto;

import com.doghood.common.security.UserRole;
import jakarta.validation.constraints.NotNull;

public record ChangeRoleRequest(
        @NotNull
        UserRole role
) {
}
