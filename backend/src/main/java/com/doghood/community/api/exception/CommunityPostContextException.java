package com.doghood.community.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class CommunityPostContextException extends ApiException {

    public CommunityPostContextException() {
        super(HttpStatus.BAD_REQUEST, "profile_city_required", "Complete owner profile with a city before using the community feed");
    }
}
