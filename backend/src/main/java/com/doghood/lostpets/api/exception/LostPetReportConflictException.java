package com.doghood.lostpets.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class LostPetReportConflictException extends ApiException {

    public LostPetReportConflictException() {
        super(HttpStatus.CONFLICT, "moderation_conflict", "Lost-pet report has already been moderated");
    }
}
