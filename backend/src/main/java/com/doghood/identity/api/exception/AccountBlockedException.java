package com.doghood.identity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AccountBlockedException extends ApiException {

    public AccountBlockedException() {
        super(HttpStatus.FORBIDDEN, "account_blocked", "Account is blocked by an administrator");
    }
}
