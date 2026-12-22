package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetReportValidationException extends ApiException {

    public LostPetReportValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Lost-pet report contains invalid fields");
    }
}
