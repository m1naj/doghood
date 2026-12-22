package com.doghood.reports.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReportAlreadyExistsException extends ApiException {

    public ReportAlreadyExistsException() {
        super(HttpStatus.CONFLICT, "report_already_exists", "You have already reported this publication");
    }
}
