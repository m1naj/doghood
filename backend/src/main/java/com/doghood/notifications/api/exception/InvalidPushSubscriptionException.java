package com.doghood.notifications.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidPushSubscriptionException extends ApiException {

    public InvalidPushSubscriptionException() {
        super(HttpStatus.BAD_REQUEST, "invalid_push_subscription", "Push subscription is invalid");
    }
}
