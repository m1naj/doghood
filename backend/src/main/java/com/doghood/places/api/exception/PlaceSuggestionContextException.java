package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceSuggestionContextException extends ApiException {

    public PlaceSuggestionContextException() {
        super(HttpStatus.BAD_REQUEST, "profile_city_required", "Complete owner profile with a city before suggesting places");
    }
}
