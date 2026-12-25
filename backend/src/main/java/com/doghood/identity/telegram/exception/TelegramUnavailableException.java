package com.doghood.identity.telegram.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class TelegramUnavailableException extends ApiException {

    public TelegramUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "telegram_unavailable",
                "Telegram phone verification is unavailable");
    }
}
