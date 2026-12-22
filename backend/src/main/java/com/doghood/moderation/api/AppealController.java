package com.doghood.moderation.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.moderation.api.dto.AppealResponse;
import com.doghood.moderation.api.dto.CreateAppealRequest;
import com.doghood.moderation.service.AppealService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/appeals")
public class AppealController {

    private final AppealService appeals;

    public AppealController(AppealService appeals) {
        this.appeals = appeals;
    }

    @PostMapping
    public ResponseEntity<AppealResponse> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateAppealRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(appeals.submit(user.userId(), request));
    }

    @GetMapping("/mine")
    public List<AppealResponse> listMine(@AuthenticationPrincipal AuthenticatedUser user) {
        return appeals.listMine(user.userId());
    }
}
