package com.doghood.attachments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class EmptyFileException extends ApiException {

    public EmptyFileException() {
        super(HttpStatus.BAD_REQUEST, "empty_file", "File is empty");
    }
}
