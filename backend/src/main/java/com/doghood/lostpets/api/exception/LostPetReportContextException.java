package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetReportContextException extends ApiException {

    public LostPetReportContextException() {
        super(HttpStatus.BAD_REQUEST, "profile_city_required", "Complete owner profile with a city before using lost-pet reports");
    }
}
