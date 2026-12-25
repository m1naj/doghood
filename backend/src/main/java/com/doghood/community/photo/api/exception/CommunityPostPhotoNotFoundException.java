package com.doghood.community.photo.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostPhotoNotFoundException extends ApiException {

    public CommunityPostPhotoNotFoundException() {
        super(HttpStatus.NOT_FOUND, "photo_not_found", "Photo not found");
    }
}
