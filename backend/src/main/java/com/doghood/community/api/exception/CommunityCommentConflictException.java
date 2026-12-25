package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityCommentConflictException extends ApiException {

    public CommunityCommentConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Comment has already been moderated");
    }
}
