package com.doghood.placecomments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceCommentNotFoundException extends ApiException {

    public PlaceCommentNotFoundException() {
        super(HttpStatus.NOT_FOUND, "comment_not_found", "Comment not found");
    }
}
