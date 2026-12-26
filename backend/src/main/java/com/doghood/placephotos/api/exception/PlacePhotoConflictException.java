package com.doghood.placephotos.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlacePhotoConflictException extends ApiException {

    public PlacePhotoConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Place photo is no longer pending moderation");
    }
}
