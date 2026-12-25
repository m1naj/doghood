package com.doghood.placecomments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceCommentConflictException extends ApiException {

    public PlaceCommentConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Comment has already been moderated");
    }
}
