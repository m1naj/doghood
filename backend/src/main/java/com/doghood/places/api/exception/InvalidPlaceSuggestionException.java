package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPlaceSuggestionException extends ApiException {

    public InvalidPlaceSuggestionException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Place suggestion contains invalid fields");
    }
}
