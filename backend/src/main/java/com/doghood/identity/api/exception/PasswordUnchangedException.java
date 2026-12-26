package com.doghood.identity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PasswordUnchangedException extends ApiException {

    public PasswordUnchangedException() {
        super(HttpStatus.BAD_REQUEST, "password_unchanged", "New password must differ from the current password");
    }
}
