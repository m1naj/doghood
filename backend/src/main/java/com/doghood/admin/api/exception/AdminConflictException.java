package com.doghood.admin.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AdminConflictException extends ApiException {

    public AdminConflictException() {
        super(HttpStatus.CONFLICT, "admin_conflict", "Admin action conflicts with the current account state");
    }
}
