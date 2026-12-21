package com.doghood.owner.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class UnsupportedLocaleException extends ApiException {

    public UnsupportedLocaleException() {
        super(HttpStatus.BAD_REQUEST, "unsupported_locale", "Locale is not supported");
    }
}
