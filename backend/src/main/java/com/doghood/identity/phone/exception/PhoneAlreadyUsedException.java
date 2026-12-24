package com.doghood.identity.phone.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PhoneAlreadyUsedException extends ApiException {

    public PhoneAlreadyUsedException() {
        super(HttpStatus.CONFLICT, "phone_already_used", "Phone number is already verified by another account");
    }
}
