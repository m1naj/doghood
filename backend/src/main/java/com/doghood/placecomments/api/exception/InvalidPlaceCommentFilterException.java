package com.doghood.placecomments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPlaceCommentFilterException extends ApiException {

    public InvalidPlaceCommentFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Comment list filters are invalid");
    }
}
