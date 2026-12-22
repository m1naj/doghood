package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AppealWindowExpiredException extends ApiException {

    public AppealWindowExpiredException() {
        super(HttpStatus.CONFLICT, "appeal_window_expired", "The appeal window has expired");
    }
}
