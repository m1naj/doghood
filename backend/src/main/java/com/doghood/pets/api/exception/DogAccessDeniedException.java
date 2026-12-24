package com.doghood.pets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class DogAccessDeniedException extends ApiException {

    public DogAccessDeniedException() {
        super(HttpStatus.FORBIDDEN, "forbidden", "Insufficient household permissions for this dog");
    }
}
