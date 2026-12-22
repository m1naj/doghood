package com.doghood.reports.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReportConflictException extends ApiException {

    public ReportConflictException() {
        super(HttpStatus.CONFLICT, "report_conflict", "The report has already been closed");
    }
}
