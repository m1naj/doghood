package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AppealNotFoundException extends ApiException {

    public AppealNotFoundException() {
        super(HttpStatus.NOT_FOUND, "appeal_not_found", "Appeal not found");
    }
}
