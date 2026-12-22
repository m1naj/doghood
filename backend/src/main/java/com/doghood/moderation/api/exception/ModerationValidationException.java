package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ModerationValidationException extends ApiException {

    public ModerationValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Moderation input is invalid");
    }
}
