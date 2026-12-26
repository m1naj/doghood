package com.doghood.community.photo.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityCommentPhotoLimitException extends ApiException {

    public CommunityCommentPhotoLimitException() {
        super(HttpStatus.CONFLICT, "comment_photo_limit_reached",
                "A comment can have at most 2 photos");
    }
}
