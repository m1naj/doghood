package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetPhotoNotAllowedException extends ApiException {

    public LostPetPhotoNotAllowedException() {
        super(HttpStatus.CONFLICT, "report_photo_not_allowed",
                "A report linked to a dog profile uses the dog's profile photo");
    }
}
