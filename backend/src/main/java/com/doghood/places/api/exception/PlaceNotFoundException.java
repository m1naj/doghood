package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceNotFoundException extends ApiException {

    public PlaceNotFoundException() {
        super(HttpStatus.NOT_FOUND, "place_not_found", "Place not found");
    }
}
