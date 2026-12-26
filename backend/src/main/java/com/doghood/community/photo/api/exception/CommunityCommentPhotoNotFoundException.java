package com.doghood.community.photo.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityCommentPhotoNotFoundException extends ApiException {

    public CommunityCommentPhotoNotFoundException() {
        super(HttpStatus.NOT_FOUND, "comment_photo_not_found", "Comment photo not found");
    }
}
