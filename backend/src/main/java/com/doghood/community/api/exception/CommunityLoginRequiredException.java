package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityLoginRequiredException extends ApiException {

    public CommunityLoginRequiredException() {
        super(HttpStatus.UNAUTHORIZED, "unauthenticated", "Sign in to use the personal feed");
    }
}
