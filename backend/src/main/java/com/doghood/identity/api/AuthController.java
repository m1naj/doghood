package com.doghood.identity.api;

import com.doghood.identity.api.dto.AuthResponse;
import com.doghood.identity.api.dto.ForgotPasswordRequest;
import com.doghood.identity.api.dto.LoginRequest;
import com.doghood.identity.api.dto.PasswordResetAcceptedResponse;
import com.doghood.identity.api.dto.RegisterRequest;
import com.doghood.identity.api.dto.RegisterResponse;
import com.doghood.identity.api.dto.ResendVerificationRequest;
import com.doghood.identity.api.dto.ResendVerificationResponse;
import com.doghood.identity.api.dto.ResetPasswordRequest;
import com.doghood.identity.api.dto.VerifyEmailRequest;
import com.doghood.identity.service.AuthService;
import com.doghood.platform.ratelimit.ClientIpResolver;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RateLimitService rateLimits;

    public AuthController(AuthService authService, RateLimitService rateLimits) {
        this.authService = authService;
        this.rateLimits = rateLimits;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        enforceIpAndEmail(
                RateLimitRule.REGISTER_IP,
                RateLimitRule.REGISTER_EMAIL,
                httpRequest,
                request.email()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/verify-email")
    public AuthResponse verifyEmail(
            @Valid @RequestBody VerifyEmailRequest request,
            HttpServletRequest httpRequest
    ) {
        rateLimits.enforce(
                RateLimitRule.VERIFY_IP,
                "ip",
                ClientIpResolver.resolve(httpRequest)
        );
        return authService.verifyEmail(request.token());
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<ResendVerificationResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request,
            HttpServletRequest httpRequest
    ) {
        enforceIpAndEmail(
                RateLimitRule.RESEND_IP,
                RateLimitRule.RESEND_EMAIL,
                httpRequest,
                request.email()
        );
        authService.resendVerification(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new ResendVerificationResponse("accepted"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<PasswordResetAcceptedResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        enforceIpAndEmail(
                RateLimitRule.PASSWORD_RESET_IP,
                RateLimitRule.PASSWORD_RESET_EMAIL,
                httpRequest,
                request.email()
        );
        authService.requestPasswordReset(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new PasswordResetAcceptedResponse("accepted"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        rateLimits.enforce(
                RateLimitRule.PASSWORD_RESET_IP,
                "ip",
                ClientIpResolver.resolve(httpRequest)
        );
        authService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public AuthResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        enforceIpAndEmail(
                RateLimitRule.LOGIN_IP,
                RateLimitRule.LOGIN_EMAIL,
                httpRequest,
                request.email()
        );
        return authService.login(request);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        authService.logout(bearerToken(authorization));
        return ResponseEntity.noContent().build();
    }

    private String bearerToken(String authorization) {
        return authorization.startsWith("Bearer ") ? authorization.substring(7).trim() : "";
    }

    private void enforceIpAndEmail(
            RateLimitRule ipRule,
            RateLimitRule emailRule,
            HttpServletRequest request,
            String rawEmail
    ) {
        String ip = ClientIpResolver.resolve(request);
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        rateLimits.enforce(ipRule, "ip", ip);
        rateLimits.enforce(emailRule, "email", email);
    }
}
