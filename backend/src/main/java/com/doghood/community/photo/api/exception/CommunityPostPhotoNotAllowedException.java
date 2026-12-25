package com.doghood.community.photo.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostPhotoNotAllowedException extends ApiException {

    public CommunityPostPhotoNotAllowedException() {
        super(HttpStatus.CONFLICT, "post_photo_not_allowed",
                "Photos can only be added before moderation or by a trusted author");
    }
}
