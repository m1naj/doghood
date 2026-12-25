package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityCommentNotFoundException extends ApiException {

    public CommunityCommentNotFoundException() {
        super(HttpStatus.NOT_FOUND, "comment_not_found", "Comment not found");
    }
}
