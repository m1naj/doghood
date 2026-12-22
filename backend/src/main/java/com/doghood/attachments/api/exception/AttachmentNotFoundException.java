package com.doghood.attachments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AttachmentNotFoundException extends ApiException {

    public AttachmentNotFoundException() {
        super(HttpStatus.NOT_FOUND, "attachment_not_found", "Attachment not found");
    }
}
