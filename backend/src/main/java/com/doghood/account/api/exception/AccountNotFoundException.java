package com.doghood.account.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AccountNotFoundException extends ApiException {

    public AccountNotFoundException() {
        super(HttpStatus.NOT_FOUND, "account_not_found", "Account not found");
    }
}
