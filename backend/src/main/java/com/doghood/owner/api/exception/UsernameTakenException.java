package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class UsernameTakenException extends ApiException {

    public UsernameTakenException() {
        super(HttpStatus.CONFLICT, "username_taken", "Username is already taken");
    }
}
