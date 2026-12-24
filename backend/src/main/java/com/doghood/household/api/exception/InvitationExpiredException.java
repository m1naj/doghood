package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvitationExpiredException extends ApiException {

    public InvitationExpiredException() {
        super(HttpStatus.CONFLICT, "invitation_expired", "Invitation has expired");
    }
}
