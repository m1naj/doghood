package com.doghood.geocoding.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class GeocodingUnavailableException extends ApiException {

    public GeocodingUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "geocoding_unavailable",
                "Address search is temporarily unavailable");
    }
}
