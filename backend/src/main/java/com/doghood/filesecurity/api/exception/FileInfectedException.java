package com.doghood.filesecurity.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class FileInfectedException extends ApiException {

    public FileInfectedException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "file_infected", "File failed the security scan");
    }
}
