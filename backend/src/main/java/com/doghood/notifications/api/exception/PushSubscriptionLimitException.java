package com.doghood.notifications.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PushSubscriptionLimitException extends ApiException {

    public PushSubscriptionLimitException() {
        super(HttpStatus.CONFLICT, "push_subscription_limit", "Push subscription limit reached");
    }
}
