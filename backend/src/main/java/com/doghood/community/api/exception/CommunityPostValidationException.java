package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostValidationException extends ApiException {

    public CommunityPostValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Post contains invalid fields");
    }
}
