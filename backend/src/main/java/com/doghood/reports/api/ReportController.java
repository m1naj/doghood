package com.doghood.reports.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.reports.api.dto.CreateReportRequest;
import com.doghood.reports.api.dto.ReportResponse;
import com.doghood.reports.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @PostMapping
    public ResponseEntity<ReportResponse> submit(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateReportRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reports.submit(user.userId(), request));
    }
}
