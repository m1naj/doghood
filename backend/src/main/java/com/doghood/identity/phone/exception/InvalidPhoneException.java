package com.doghood.identity.phone.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPhoneException extends ApiException {

    public InvalidPhoneException() {
        super(HttpStatus.BAD_REQUEST, "invalid_phone", "Phone number is invalid");
    }
}
