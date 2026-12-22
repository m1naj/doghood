package com.doghood.health.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class HealthEventValidationException extends ApiException {

    public HealthEventValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Health event fields are inconsistent");
    }
}
