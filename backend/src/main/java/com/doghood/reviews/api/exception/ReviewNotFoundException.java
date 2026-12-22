package com.doghood.reviews.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReviewNotFoundException extends ApiException {

    public ReviewNotFoundException() {
        super(HttpStatus.NOT_FOUND, "review_not_found", "Review not found");
    }
}
