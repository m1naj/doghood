package com.doghood.account.api;

import com.doghood.account.api.dto.AccountExportResponse;
import com.doghood.account.api.dto.DeleteAccountRequest;
import com.doghood.account.service.AccountDeletionService;
import com.doghood.account.service.AccountExportService;
import com.doghood.common.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;

@RestController
@RequestMapping("/api/v1/me")
public class AccountController {

    private final AccountExportService exports;
    private final AccountDeletionService deletion;

    public AccountController(AccountExportService exports, AccountDeletionService deletion) {
        this.exports = exports;
        this.deletion = deletion;
    }

    @GetMapping("/export")
    public ResponseEntity<AccountExportResponse> export(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        AccountExportResponse body = exports.export(user.userId());
        String filename = "doghood-export-" + LocalDate.now(ZoneOffset.UTC) + ".json";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString()
                )
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(body);
    }

    @PostMapping("/delete")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody DeleteAccountRequest request
    ) {
        deletion.deleteAccount(user.userId(), request);
        return ResponseEntity.noContent().build();
    }
}
