package com.doghood.owner.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.owner.api.dto.ChangeCityRequest;
import com.doghood.owner.api.dto.OnboardingRequest;
import com.doghood.owner.api.dto.OwnerProfileResponse;
import com.doghood.owner.service.OwnerProfileService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OwnerProfileController {

    private final OwnerProfileService profiles;

    public OwnerProfileController(OwnerProfileService profiles) {
        this.profiles = profiles;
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
}
