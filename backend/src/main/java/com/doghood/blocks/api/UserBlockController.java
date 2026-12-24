package com.doghood.blocks.api;

import com.doghood.blocks.api.dto.BlockResponse;
import com.doghood.blocks.api.dto.CreateBlockRequest;
import com.doghood.blocks.service.UserBlockService;
import com.doghood.common.security.AuthenticatedUser;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/blocks")
public class UserBlockController {

    private final UserBlockService blocks;

    public UserBlockController(UserBlockService blocks) {
        this.blocks = blocks;
    }

    @PostMapping
    public ResponseEntity<BlockResponse> block(
            @AuthenticationPrincipal AuthenticatedUser blocker,
            @Valid @RequestBody CreateBlockRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(blocks.block(blocker.userId(), request));
    }

    @GetMapping
    public List<BlockResponse> list(@AuthenticationPrincipal AuthenticatedUser blocker) {
        return blocks.list(blocker.userId());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> unblock(
            @AuthenticationPrincipal AuthenticatedUser blocker,
            @PathVariable UUID id
    ) {
        blocks.unblock(blocker.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
