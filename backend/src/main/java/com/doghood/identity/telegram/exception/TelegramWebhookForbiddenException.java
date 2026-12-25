package com.doghood.identity.telegram.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class TelegramWebhookForbiddenException extends ApiException {

    public TelegramWebhookForbiddenException() {
        super(HttpStatus.FORBIDDEN, "forbidden", "Webhook secret is invalid");
    }
}
