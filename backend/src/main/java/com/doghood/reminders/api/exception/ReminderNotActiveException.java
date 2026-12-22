package com.doghood.reminders.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReminderNotActiveException extends ApiException {

    public ReminderNotActiveException() {
        super(HttpStatus.CONFLICT, "reminder_not_active", "Reminder is already completed");
    }
}
