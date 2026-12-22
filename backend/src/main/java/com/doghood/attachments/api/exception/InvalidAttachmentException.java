package com.doghood.attachments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidAttachmentException extends ApiException {

    public InvalidAttachmentException() {
        super(HttpStatus.BAD_REQUEST, "invalid_request", "Attachment could not be processed");
    }
}
