package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceSuggestionConflictException extends ApiException {

    public PlaceSuggestionConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Place suggestion has already been moderated");
    }
}
