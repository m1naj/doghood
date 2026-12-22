package com.doghood.reports.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class ReportOwnContentException extends ApiException {

    public ReportOwnContentException() {
        super(HttpStatus.BAD_REQUEST, "report_own_content", "You cannot report your own content");
    }
}
