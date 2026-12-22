package com.doghood.attachments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class FileTooLargeException extends ApiException {

    public FileTooLargeException() {
        super(HttpStatus.PAYLOAD_TOO_LARGE, "file_too_large", "File exceeds the upload limit");
    }
}
