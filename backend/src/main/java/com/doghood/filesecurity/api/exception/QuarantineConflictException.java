package com.doghood.filesecurity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class QuarantineConflictException extends ApiException {

    public QuarantineConflictException() {
        super(HttpStatus.CONFLICT, "quarantine_conflict", "Quarantined file has already been purged");
    }
}
