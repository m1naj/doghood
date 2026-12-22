package com.doghood.identity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidCityFilterException extends ApiException {

    public InvalidCityFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "City search filters are invalid");
    }
}
