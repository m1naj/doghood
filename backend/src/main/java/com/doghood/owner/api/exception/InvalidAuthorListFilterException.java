package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidAuthorListFilterException extends ApiException {

    public InvalidAuthorListFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Invalid pagination parameters");
    }
}
