package com.doghood.attachments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class UnsupportedFileTypeException extends ApiException {

    public UnsupportedFileTypeException() {
        super(HttpStatus.BAD_REQUEST, "unsupported_file_type",
                "Only JPEG, PNG, WebP images (and PDF for health attachments) are allowed");
    }
}
