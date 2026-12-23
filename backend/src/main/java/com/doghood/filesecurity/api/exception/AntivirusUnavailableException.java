package com.doghood.filesecurity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AntivirusUnavailableException extends ApiException {

    public AntivirusUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "file_scan_unavailable", "File security scan is unavailable");
    }
}
