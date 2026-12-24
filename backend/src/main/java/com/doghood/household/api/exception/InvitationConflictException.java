package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvitationConflictException extends ApiException {

    public InvitationConflictException() {
        super(HttpStatus.CONFLICT, "invitation_conflict", "Invitation is no longer pending");
    }
}
