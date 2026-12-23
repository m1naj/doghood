package com.doghood.account.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPasswordException extends ApiException {

    public InvalidPasswordException() {
        super(HttpStatus.FORBIDDEN, "invalid_password", "Password confirmation failed");
    }
}
