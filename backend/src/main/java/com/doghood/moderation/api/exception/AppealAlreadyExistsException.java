package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AppealAlreadyExistsException extends ApiException {

    public AppealAlreadyExistsException() {
        super(HttpStatus.CONFLICT, "appeal_already_exists", "An appeal for this publication already exists");
    }
}
