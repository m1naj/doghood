package com.doghood.pets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class DogPassportValidationException extends ApiException {

    public DogPassportValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Passport fields are invalid");
    }
}
