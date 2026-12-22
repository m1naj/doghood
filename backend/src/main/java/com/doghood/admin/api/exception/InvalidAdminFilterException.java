package com.doghood.admin.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidAdminFilterException extends ApiException {

    public InvalidAdminFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Admin filter is invalid");
    }
}
