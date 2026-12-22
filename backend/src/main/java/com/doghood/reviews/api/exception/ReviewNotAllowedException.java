package com.doghood.reviews.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReviewNotAllowedException extends ApiException {

    public ReviewNotAllowedException() {
        super(HttpStatus.BAD_REQUEST, "review_not_allowed", "Demo places cannot be reviewed");
    }
}
