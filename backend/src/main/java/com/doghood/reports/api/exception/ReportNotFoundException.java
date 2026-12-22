package com.doghood.reports.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReportNotFoundException extends ApiException {

    public ReportNotFoundException() {
        super(HttpStatus.NOT_FOUND, "report_not_found", "Report not found");
    }
}
