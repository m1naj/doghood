package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PlaceImportUnavailableException extends ApiException {

    public PlaceImportUnavailableException() {
        super(HttpStatus.CONFLICT, "place_import_unavailable", "Pilot launch city is not configured for place import");
    }
}
