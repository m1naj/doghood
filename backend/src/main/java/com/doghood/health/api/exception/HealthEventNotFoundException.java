package com.doghood.health.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class HealthEventNotFoundException extends ApiException {

    public HealthEventNotFoundException() {
        super(HttpStatus.NOT_FOUND, "health_event_not_found", "Health event not found");
    }
}
