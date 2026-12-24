package com.doghood.notifications.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PushUnavailableException extends ApiException {

    public PushUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "push_unavailable", "Push notifications are not configured");
    }
}
