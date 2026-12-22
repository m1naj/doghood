package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostNotFoundException extends ApiException {

    public CommunityPostNotFoundException() {
        super(HttpStatus.NOT_FOUND, "post_not_found", "Post not found");
    }
}
