package com.doghood.placephotos.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlacePhotoValidationException extends ApiException {

    public PlacePhotoValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Validation failed");
    }
}
