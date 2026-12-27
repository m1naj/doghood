package com.doghood.gallery.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class GalleryValidationException extends ApiException {

    public GalleryValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Gallery photo fields are invalid");
    }
}
