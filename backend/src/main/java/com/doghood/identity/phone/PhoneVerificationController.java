package com.doghood.identity.phone;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.identity.phone.dto.PhoneCodeRequest;
import com.doghood.identity.phone.dto.PhoneCodeSentResponse;
import com.doghood.identity.phone.dto.PhoneVerifiedResponse;
import com.doghood.identity.phone.dto.PhoneVerifyRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/phone")
public class PhoneVerificationController {

    private final PhoneVerificationService phones;

    public PhoneVerificationController(PhoneVerificationService phones) {
        this.phones = phones;
    }

    @PostMapping("/request")
    public ResponseEntity<PhoneCodeSentResponse> requestCode(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PhoneCodeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(phones.requestCode(user.userId(), request.phone()));
    }

    @PostMapping("/verify")
    public PhoneVerifiedResponse verifyCode(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PhoneVerifyRequest request
    ) {
        return phones.verifyCode(user.userId(), request.phone(), request.code());
    }
}
