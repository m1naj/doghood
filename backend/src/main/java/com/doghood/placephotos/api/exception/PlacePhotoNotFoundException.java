package com.doghood.placephotos.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlacePhotoNotFoundException extends ApiException {

    public PlacePhotoNotFoundException() {
        super(HttpStatus.NOT_FOUND, "place_photo_not_found", "Place photo not found");
    }
}
