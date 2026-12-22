package com.doghood.reports.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReportTargetNotFoundException extends ApiException {

    public ReportTargetNotFoundException() {
        super(HttpStatus.NOT_FOUND, "report_target_not_found", "Reported content was not found");
    }
}
