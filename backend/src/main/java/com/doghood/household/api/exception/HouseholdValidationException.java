package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class HouseholdValidationException extends ApiException {

    public HouseholdValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Request contains invalid fields");
    }
}
