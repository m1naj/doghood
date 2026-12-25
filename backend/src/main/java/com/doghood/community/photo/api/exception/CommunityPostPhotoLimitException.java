package com.doghood.community.photo.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostPhotoLimitException extends ApiException {

    public CommunityPostPhotoLimitException() {
        super(HttpStatus.CONFLICT, "post_photo_limit_reached",
                "A post can have at most 4 photos");
    }
}
