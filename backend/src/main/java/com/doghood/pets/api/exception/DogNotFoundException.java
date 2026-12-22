package com.doghood.pets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class DogNotFoundException extends ApiException {

    public DogNotFoundException() {
        super(HttpStatus.NOT_FOUND, "dog_not_found", "Dog profile not found");
    }
}
