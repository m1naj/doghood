package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AppealTargetNotFoundException extends ApiException {

    public AppealTargetNotFoundException() {
        super(HttpStatus.NOT_FOUND, "appeal_target_not_found", "Publication not found");
    }
}
