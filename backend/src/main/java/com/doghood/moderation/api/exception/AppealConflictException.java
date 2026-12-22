package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AppealConflictException extends ApiException {

    public AppealConflictException() {
        super(HttpStatus.CONFLICT, "appeal_conflict", "The appeal has already been decided or its publication is unavailable");
    }
}
