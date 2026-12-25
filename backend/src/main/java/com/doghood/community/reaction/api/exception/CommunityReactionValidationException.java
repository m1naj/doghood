package com.doghood.community.reaction.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityReactionValidationException extends ApiException {

    public CommunityReactionValidationException() {
        super(HttpStatus.BAD_REQUEST, "validation_error", "Reaction contains invalid fields");
    }
}
