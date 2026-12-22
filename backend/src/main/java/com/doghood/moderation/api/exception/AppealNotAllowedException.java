package com.doghood.moderation.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class AppealNotAllowedException extends ApiException {

    public AppealNotAllowedException() {
        super(HttpStatus.CONFLICT, "appeal_not_allowed", "Only a rejected publication can be appealed");
    }
}
