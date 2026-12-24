package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetPhotoLockedException extends ApiException {

    public LostPetPhotoLockedException() {
        super(HttpStatus.CONFLICT, "report_photo_locked",
                "Report photo can be changed only while the report is awaiting moderation");
    }
}
