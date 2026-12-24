package com.doghood.identity.phone.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PhoneCodeInvalidException extends ApiException {

    public PhoneCodeInvalidException() {
        super(HttpStatus.BAD_REQUEST, "phone_code_invalid", "Phone verification code is invalid or expired");
    }
}
