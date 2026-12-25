package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class FollowSelfException extends ApiException {

    public FollowSelfException() {
        super(HttpStatus.BAD_REQUEST, "follow_self", "You cannot follow yourself");
    }
}
