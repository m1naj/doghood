package com.doghood.community.photo.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityCommentPhotoNotAllowedException extends ApiException {

    public CommunityCommentPhotoNotAllowedException() {
        super(HttpStatus.CONFLICT, "comment_photo_not_allowed",
                "Photos can only be added while a comment is pending or by a trusted author while still trusted");
    }
}
