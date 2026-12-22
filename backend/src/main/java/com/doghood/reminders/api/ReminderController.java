package com.doghood.reminders.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.reminders.api.dto.ReminderRequest;
import com.doghood.reminders.api.dto.ReminderResponse;
import com.doghood.reminders.service.ReminderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reminders")
public class ReminderController {

    private final ReminderService reminders;

    public ReminderController(ReminderService reminders) {
        this.reminders = reminders;
    }

    @PostMapping
    public ResponseEntity<ReminderResponse> create(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @Valid @RequestBody ReminderRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reminders.create(owner, request));
    }

    @GetMapping
    public List<ReminderResponse> list(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @RequestParam(required = false) UUID dogId
    ) {
        return reminders.list(owner, dogId);
    }

    @PostMapping("/{id}/complete")
    public ReminderResponse complete(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        return reminders.complete(owner, id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        reminders.delete(owner, id);
        return ResponseEntity.noContent().build();
    }
}
