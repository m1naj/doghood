package com.doghood.filesecurity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class QuarantineFileNotFoundException extends ApiException {

    public QuarantineFileNotFoundException() {
        super(HttpStatus.NOT_FOUND, "quarantine_file_not_found", "Quarantined file not found");
    }
}
