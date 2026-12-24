package com.doghood.common.api;

import org.springframework.http.HttpStatus;

public class CityRequiredException extends ApiException {

    public CityRequiredException() {
        super(HttpStatus.BAD_REQUEST, "city_required", "cityId is required for a public feed");
    }
}
