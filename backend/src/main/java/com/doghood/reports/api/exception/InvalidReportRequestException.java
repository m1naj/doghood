package com.doghood.reports.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidReportRequestException extends ApiException {

    public InvalidReportRequestException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Report input is invalid");
    }
}
