package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidCommunityFilterException extends ApiException {

    public InvalidCommunityFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Community feed filters are invalid");
    }
}
