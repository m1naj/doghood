package com.doghood.placephotos.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlacePhotoLimitException extends ApiException {

    public PlacePhotoLimitException() {
        super(HttpStatus.CONFLICT, "place_photo_limit_reached",
                "A place can have at most 6 pending or published photos");
    }
}
