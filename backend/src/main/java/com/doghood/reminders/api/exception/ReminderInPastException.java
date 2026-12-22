package com.doghood.reminders.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReminderInPastException extends ApiException {

    public ReminderInPastException() {
        super(HttpStatus.BAD_REQUEST, "reminder_in_past", "Reminder time must be in the future");
    }
}
