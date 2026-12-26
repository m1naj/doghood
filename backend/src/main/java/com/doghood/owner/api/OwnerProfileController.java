package com.doghood.owner.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.identity.api.dto.ChangePasswordRequest;
import com.doghood.identity.service.AuthService;
import com.doghood.owner.api.dto.ChangeCityRequest;
import com.doghood.owner.api.dto.OnboardingRequest;
import com.doghood.owner.api.dto.OwnerProfileResponse;
import com.doghood.owner.api.dto.UpdateAuthorProfileRequest;
import com.doghood.owner.service.OwnerProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class OwnerProfileController {

    private final OwnerProfileService profiles;
    private final AuthService auth;

    public OwnerProfileController(OwnerProfileService profiles, AuthService auth) {
        this.profiles = profiles;
        this.auth = auth;
    }

    @GetMapping("/me")
    public OwnerProfileResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return profiles.getForUser(user.userId());
    }

    @PatchMapping("/me/onboarding")
    public OwnerProfileResponse completeOnboarding(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody OnboardingRequest request
    ) {
        return profiles.completeOnboarding(user.userId(), request);
    }

    @PatchMapping("/me/city")
    public OwnerProfileResponse changeCity(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChangeCityRequest request
    ) {
        return profiles.changeCity(user.userId(), request);
    }

    @PatchMapping("/me/profile")
    public OwnerProfileResponse updatePublicProfile(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UpdateAuthorProfileRequest request
    ) {
        return profiles.updatePublicProfile(user.userId(), request);
    }

    @PutMapping(
            value = "/me/profile/avatar",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public OwnerProfileResponse uploadAvatar(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestPart("file") MultipartFile file
    ) {
        return profiles.uploadAvatar(user.userId(), file);
    }

    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        String currentToken = authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim()
                : "";
        auth.changePassword(user.userId(), currentToken, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/me/profile/avatar")
    public OwnerProfileResponse deleteAvatar(@AuthenticationPrincipal AuthenticatedUser user) {
        return profiles.deleteAvatar(user.userId());
    }
}
