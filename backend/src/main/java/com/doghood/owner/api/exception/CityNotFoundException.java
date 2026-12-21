package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CityNotFoundException extends ApiException {

    public CityNotFoundException() {
        super(HttpStatus.NOT_FOUND, "city_not_found", "City was not found");
    }
}
