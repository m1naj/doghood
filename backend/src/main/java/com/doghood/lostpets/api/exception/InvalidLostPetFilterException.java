package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidLostPetFilterException extends ApiException {

    public InvalidLostPetFilterException() {
        super(HttpStatus.BAD_REQUEST, "invalid_filter", "Lost-pet report filters are invalid");
    }
}
