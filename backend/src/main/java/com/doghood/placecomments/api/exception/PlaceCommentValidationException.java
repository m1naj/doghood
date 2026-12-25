package com.doghood.placecomments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceCommentValidationException extends ApiException {

    public PlaceCommentValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Comment contains invalid fields");
    }
}
