package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ProfileNotFoundException extends ApiException {

    public ProfileNotFoundException() {
        super(HttpStatus.NOT_FOUND, "profile_not_found", "Profile not found");
    }
}
