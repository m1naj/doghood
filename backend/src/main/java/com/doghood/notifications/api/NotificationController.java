package com.doghood.notifications.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.notifications.api.dto.NotificationSettingsResponse;
import com.doghood.notifications.api.dto.PushSubscriptionRequest;
import com.doghood.notifications.api.dto.PushSubscriptionResponse;
import com.doghood.notifications.api.dto.UnsubscribePushRequest;
import com.doghood.notifications.api.dto.UpdateNotificationPreferencesRequest;
import com.doghood.notifications.service.NotificationSettingsService;
import com.doghood.notifications.service.NotificationSettingsService.PushSubscriptionResult;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationSettingsService settings;

    public NotificationController(NotificationSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping("/settings")
    public ResponseEntity<NotificationSettingsResponse> getSettings(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(settings.getSettings(user.userId()));
    }

    @PatchMapping("/preferences")
    public ResponseEntity<NotificationSettingsResponse> updatePreferences(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UpdateNotificationPreferencesRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(settings.updatePreferences(user.userId(), request));
    }

    @PostMapping("/push/subscriptions")
    public ResponseEntity<PushSubscriptionResponse> subscribe(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody(required = false) PushSubscriptionRequest request
    ) {
        PushSubscriptionResult result = settings.subscribe(user.userId(), request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.subscription());
    }

    @DeleteMapping("/push/subscriptions")
    public ResponseEntity<Void> unsubscribe(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody(required = false) UnsubscribePushRequest request
    ) {
        settings.unsubscribe(user.userId(), request == null ? null : request.endpoint());
        return ResponseEntity.noContent().build();
    }
}
