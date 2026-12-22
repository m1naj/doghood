package com.doghood.reminders.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReminderNotFoundException extends ApiException {

    public ReminderNotFoundException() {
        super(HttpStatus.NOT_FOUND, "reminder_not_found", "Reminder not found");
    }
}
