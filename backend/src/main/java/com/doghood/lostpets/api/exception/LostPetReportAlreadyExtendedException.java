package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetReportAlreadyExtendedException extends ApiException {

    public LostPetReportAlreadyExtendedException() {
        super(HttpStatus.CONFLICT, "report_already_extended",
                "Lost-pet report has already been extended once");
    }
}
