package com.doghood.reviews.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReviewValidationException extends ApiException {

    public ReviewValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Review contains invalid fields");
    }
}
