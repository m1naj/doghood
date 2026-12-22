package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetReportNotFoundException extends ApiException {

    public LostPetReportNotFoundException() {
        super(HttpStatus.NOT_FOUND, "lost_pet_report_not_found", "Lost-pet report not found");
    }
}
