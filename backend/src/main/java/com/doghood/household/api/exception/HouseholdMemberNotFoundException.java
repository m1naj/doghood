package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class HouseholdMemberNotFoundException extends ApiException {

    public HouseholdMemberNotFoundException() {
        super(HttpStatus.NOT_FOUND, "household_member_not_found", "Household member was not found");
    }
}
