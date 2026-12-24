package com.doghood.household.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.household.api.dto.HouseholdInvitationPreviewResponse;
import com.doghood.household.api.dto.HouseholdInvitationRequest;
import com.doghood.household.api.dto.HouseholdInvitationResponse;
import com.doghood.household.api.dto.HouseholdMemberResponse;
import com.doghood.household.api.dto.HouseholdMemberRoleRequest;
import com.doghood.household.api.dto.HouseholdOverviewResponse;
import com.doghood.household.api.dto.SharedHouseholdResponse;
import com.doghood.household.service.HouseholdService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/household")
public class HouseholdController {

    private final HouseholdService household;

    public HouseholdController(HouseholdService household) {
        this.household = household;
    }

    @GetMapping
    public HouseholdOverviewResponse overview(@AuthenticationPrincipal AuthenticatedUser user) {
        return household.overview(user);
    }

    @PostMapping("/invitations")
    public ResponseEntity<HouseholdInvitationResponse> invite(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody(required = false) HouseholdInvitationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(household.invite(user, request));
    }

    @GetMapping("/invitations/{token}")
    public HouseholdInvitationPreviewResponse preview(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable String token
    ) {
        return household.preview(user, token);
    }

    @PostMapping("/invitations/{token}/accept")
    public SharedHouseholdResponse accept(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable String token
    ) {
        return household.accept(user, token);
    }

    @PostMapping("/invitations/{token}/decline")
    public ResponseEntity<Void> decline(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable String token
    ) {
        household.decline(user, token);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/invitations/{invitationId}")
    public ResponseEntity<Void> revoke(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID invitationId
    ) {
        household.revokeInvitation(user, invitationId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/members/{memberUserId}")
    public HouseholdMemberResponse changeRole(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID memberUserId,
            @RequestBody(required = false) HouseholdMemberRoleRequest request
    ) {
        return household.changeMemberRole(user, memberUserId, request);
    }

    @DeleteMapping("/members/{memberUserId}")
    public ResponseEntity<Void> removeMember(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID memberUserId
    ) {
        household.removeMember(user, memberUserId);
        return ResponseEntity.noContent().build();
    }
}
