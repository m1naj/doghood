package com.doghood.filesecurity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidFileStructureException extends ApiException {

    public InvalidFileStructureException() {
        super(HttpStatus.BAD_REQUEST, "invalid_file", "File is damaged or has an unsupported structure");
    }
}
