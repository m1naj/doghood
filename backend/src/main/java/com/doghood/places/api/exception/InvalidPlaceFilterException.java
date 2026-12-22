package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPlaceFilterException extends ApiException {

    public InvalidPlaceFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Place search filters are invalid");
    }
}
