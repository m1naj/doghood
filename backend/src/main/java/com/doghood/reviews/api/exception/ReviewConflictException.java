package com.doghood.reviews.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReviewConflictException extends ApiException {

    public ReviewConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Review has already been moderated");
    }
}
