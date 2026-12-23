package com.doghood.account.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class DeleteConfirmationException extends ApiException {

    public DeleteConfirmationException() {
        super(HttpStatus.BAD_REQUEST, "confirmation_mismatch", "Delete confirmation phrase does not match");
    }
}
