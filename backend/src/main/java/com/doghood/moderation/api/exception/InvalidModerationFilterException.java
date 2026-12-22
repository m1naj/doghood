package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidModerationFilterException extends ApiException {

    public InvalidModerationFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Moderation filters are invalid");
    }
}
