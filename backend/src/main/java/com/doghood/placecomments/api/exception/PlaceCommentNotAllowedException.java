package com.doghood.placecomments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceCommentNotAllowedException extends ApiException {

    public PlaceCommentNotAllowedException() {
        super(HttpStatus.BAD_REQUEST, "comment_not_allowed", "Demo places cannot be commented");
    }
}
