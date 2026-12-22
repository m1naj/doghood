package com.doghood.reminders.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class TimezoneUnavailableException extends ApiException {

    public TimezoneUnavailableException() {
        super(HttpStatus.CONFLICT, "timezone_unavailable", "Owner city time zone is required to schedule reminders");
    }
}
