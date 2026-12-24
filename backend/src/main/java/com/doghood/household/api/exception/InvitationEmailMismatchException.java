package com.doghood.household.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvitationEmailMismatchException extends ApiException {

    public InvitationEmailMismatchException() {
        super(HttpStatus.FORBIDDEN, "invitation_email_mismatch",
                "Invitation belongs to another email address");
    }
}
