package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class HouseholdConflictException extends ApiException {

    public HouseholdConflictException() {
        super(HttpStatus.CONFLICT, "household_conflict",
                "Invitation already pending or user is already a household member");
    }
}
