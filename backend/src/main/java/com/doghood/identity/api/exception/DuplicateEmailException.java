package com.doghood.identity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class DuplicateEmailException extends ApiException {

    public DuplicateEmailException() {
        super(HttpStatus.CONFLICT, "email_already_used", "Email is already registered");
    }
}
