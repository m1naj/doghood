package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityCommentValidationException extends ApiException {

    public CommunityCommentValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Comment contains invalid fields");
    }
}
