package com.doghood.attachments.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AttachmentAlreadyUsedException extends ApiException {

    public AttachmentAlreadyUsedException() {
        super(HttpStatus.CONFLICT, "attachment_already_used", "Attachment is already linked to a health event");
    }
}
