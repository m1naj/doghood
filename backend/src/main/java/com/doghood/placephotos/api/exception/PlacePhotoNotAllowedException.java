package com.doghood.placephotos.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlacePhotoNotAllowedException extends ApiException {

    public PlacePhotoNotAllowedException() {
        super(HttpStatus.CONFLICT, "place_photo_not_allowed",
                "Photos cannot be attached to demo places");
    }
}
