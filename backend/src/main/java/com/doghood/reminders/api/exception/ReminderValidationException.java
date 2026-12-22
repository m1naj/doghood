package com.doghood.reminders.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReminderValidationException extends ApiException {

    public ReminderValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Reminder fields are invalid");
    }
}
