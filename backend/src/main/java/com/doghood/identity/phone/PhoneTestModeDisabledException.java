package com.doghood.identity.phone;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class PhoneTestModeDisabledException extends ApiException {

    public PhoneTestModeDisabledException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "phone_test_mode_disabled",
                "Phone email test mode is disabled");
    }
}
