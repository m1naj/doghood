package com.doghood.reviews.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReviewAlreadyExistsException extends ApiException {

    public ReviewAlreadyExistsException() {
        super(HttpStatus.CONFLICT, "review_already_exists", "Review for this place already exists");
    }
}
