package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostConflictException extends ApiException {

    public CommunityPostConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Post has already been moderated");
    }
}
