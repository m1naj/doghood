package com.doghood.admin.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AdminValidationException extends ApiException {

    public AdminValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Admin input is invalid");
    }
}
