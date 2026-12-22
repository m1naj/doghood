package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetReportNotActiveException extends ApiException {

    public LostPetReportNotActiveException() {
        super(HttpStatus.CONFLICT, "report_not_active", "Lost-pet report is not active");
    }
}
