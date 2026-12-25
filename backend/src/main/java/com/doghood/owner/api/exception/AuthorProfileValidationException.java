package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AuthorProfileValidationException extends ApiException {

    public AuthorProfileValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Profile fields are invalid");
    }
}
