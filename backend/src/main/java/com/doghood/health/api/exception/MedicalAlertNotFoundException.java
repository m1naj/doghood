package com.doghood.health.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class MedicalAlertNotFoundException extends ApiException {

    public MedicalAlertNotFoundException() {
        super(HttpStatus.NOT_FOUND, "medical_alert_not_found", "Medical alert not found");
    }
}
