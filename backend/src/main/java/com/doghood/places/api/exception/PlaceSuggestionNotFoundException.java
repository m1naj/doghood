package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceSuggestionNotFoundException extends ApiException {

    public PlaceSuggestionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "suggestion_not_found", "Place suggestion not found");
    }
}
