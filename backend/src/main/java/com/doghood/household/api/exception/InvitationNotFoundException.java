package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvitationNotFoundException extends ApiException {

    public InvitationNotFoundException() {
        super(HttpStatus.NOT_FOUND, "invitation_not_found", "Invitation was not found");
    }
}
