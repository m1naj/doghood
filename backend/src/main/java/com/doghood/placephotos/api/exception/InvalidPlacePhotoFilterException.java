package com.doghood.placephotos.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPlacePhotoFilterException extends ApiException {

    public InvalidPlacePhotoFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Invalid pagination parameters");
    }
}
