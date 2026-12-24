package com.doghood.pets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPublicDogFilterException extends ApiException {

    public InvalidPublicDogFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Public dog card filters are invalid");
    }
}
