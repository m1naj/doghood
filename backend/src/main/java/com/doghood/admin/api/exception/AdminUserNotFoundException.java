package com.doghood.admin.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AdminUserNotFoundException extends ApiException {

    public AdminUserNotFoundException() {
        super(HttpStatus.NOT_FOUND, "user_not_found", "User not found");
    }
}
