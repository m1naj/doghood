package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidAppealRequestException extends ApiException {

    public InvalidAppealRequestException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Appeal input is invalid");
    }
}
