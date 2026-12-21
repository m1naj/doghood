package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class OwnerProfileNotFoundException extends ApiException {

    public OwnerProfileNotFoundException() {
        super(HttpStatus.NOT_FOUND, "profile_not_found", "Owner profile was not found");
    }
}
