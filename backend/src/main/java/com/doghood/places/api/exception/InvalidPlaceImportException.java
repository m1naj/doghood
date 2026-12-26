package com.doghood.places.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Validation failure for an admin place import. The detail is a fixed,
 * server-authored explanation (e.g. a row number); user-supplied values are
 * never echoed.
 */
public class InvalidPlaceImportException extends ApiException {

    public InvalidPlaceImportException(String detail) {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Place import is invalid: " + detail);
    }
}
