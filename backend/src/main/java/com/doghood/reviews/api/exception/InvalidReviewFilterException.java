package com.doghood.reviews.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidReviewFilterException extends ApiException {

    public InvalidReviewFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Review list filters are invalid");
    }
}
