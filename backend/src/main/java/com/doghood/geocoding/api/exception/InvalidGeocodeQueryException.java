package com.doghood.geocoding.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidGeocodeQueryException extends ApiException {

    public InvalidGeocodeQueryException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Geocode query or city is invalid");
    }
}
