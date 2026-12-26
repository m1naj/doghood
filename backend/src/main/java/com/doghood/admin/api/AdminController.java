package com.doghood.admin.api;

import com.doghood.admin.api.dto.AdminAppealPageResponse;
import com.doghood.admin.api.dto.AdminAuditPageResponse;
import com.doghood.admin.api.dto.AdminOverviewResponse;
import com.doghood.admin.api.dto.AdminPublicationPageResponse;
import com.doghood.admin.api.dto.AdminQuarantinePageResponse;
import com.doghood.admin.api.dto.AdminReportPageResponse;
import com.doghood.admin.api.dto.AdminUserItem;
import com.doghood.admin.api.dto.AdminUserPageResponse;
import com.doghood.admin.api.dto.AppealDecisionRequest;
import com.doghood.admin.api.dto.BlockUserRequest;
import com.doghood.admin.api.dto.ChangeRoleRequest;
import com.doghood.admin.api.dto.ChangeUserTrustRequest;
import com.doghood.admin.api.dto.ReportResolutionRequest;
import com.doghood.admin.service.AdminQueryService;
import com.doghood.admin.service.AdminUserService;
import com.doghood.common.security.AuthenticatedUser;
import com.doghood.filesecurity.api.dto.QuarantinePurgeResponse;
import com.doghood.filesecurity.service.QuarantineService;
import com.doghood.moderation.api.dto.AppealResponse;
import com.doghood.moderation.service.AppealService;
import com.doghood.places.api.dto.PlaceImportRequest;
import com.doghood.places.api.dto.PlaceImportResponse;
import com.doghood.places.service.PlaceImportService;
import com.doghood.platform.readiness.LaunchReadinessResponse;
import com.doghood.platform.readiness.LaunchReadinessService;
import com.doghood.reports.api.dto.ReportDecisionResponse;
import com.doghood.reports.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminQueryService queries;
    private final AdminUserService users;
    private final AppealService appeals;
    private final ReportService reports;
    private final QuarantineService quarantine;
    private final PlaceImportService placeImports;
    private final LaunchReadinessService readiness;

    public AdminController(
            AdminQueryService queries,
            AdminUserService users,
            AppealService appeals,
            ReportService reports,
            QuarantineService quarantine,
            PlaceImportService placeImports,
            LaunchReadinessService readiness
    ) {
        this.queries = queries;
        this.users = users;
        this.appeals = appeals;
        this.reports = reports;
        this.quarantine = quarantine;
        this.placeImports = placeImports;
        this.readiness = readiness;
    }

    @GetMapping("/overview")
    public AdminOverviewResponse overview() {
        return queries.overview();
    }

    @GetMapping("/publications")
    public AdminPublicationPageResponse publications(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return queries.publications(type, state, limit, offset);
    }

    @GetMapping("/reports")
    public AdminReportPageResponse reports(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return queries.reports(status, limit, offset);
    }

    @PostMapping("/reports/{id}/resolve")
    public ResponseEntity<ReportDecisionResponse> resolveReport(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ReportResolutionRequest request
    ) {
        return ResponseEntity.ok(reports.resolve(
                admin.userId(), id, request == null ? null : request.note()));
    }

    @PostMapping("/reports/{id}/dismiss")
    public ResponseEntity<ReportDecisionResponse> dismissReport(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ReportResolutionRequest request
    ) {
        return ResponseEntity.ok(reports.dismiss(
                admin.userId(), id, request == null ? null : request.note()));
    }

    @GetMapping("/appeals")
    public AdminAppealPageResponse appeals(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return queries.appeals(status, limit, offset);
    }

    @PostMapping("/appeals/{id}/uphold")
    public ResponseEntity<AppealResponse> upholdAppeal(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) AppealDecisionRequest request
    ) {
        return ResponseEntity.ok(appeals.decide(
                admin.userId(), id, false, request == null ? null : request.note()));
    }

    @PostMapping("/appeals/{id}/overturn")
    public ResponseEntity<AppealResponse> overturnAppeal(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) AppealDecisionRequest request
    ) {
        return ResponseEntity.ok(appeals.decide(
                admin.userId(), id, true, request == null ? null : request.note()));
    }

    @GetMapping("/users")
    public AdminUserPageResponse users(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return queries.users(q, status, role, limit, offset);
    }

    @PatchMapping("/users/{id}/role")
    public AdminUserItem changeRole(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody ChangeRoleRequest request
    ) {
        return users.changeRole(admin.userId(), id, request.role());
    }

    @PatchMapping("/users/{id}/trust")
    public AdminUserItem changeTrust(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody ChangeUserTrustRequest request
    ) {
        return users.changeTrust(admin.userId(), id, request.trusted());
    }

    @PostMapping("/users/{id}/block")
    public AdminUserItem blockUser(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id,
            @Valid @RequestBody BlockUserRequest request
    ) {
        return users.block(admin.userId(), id, request.reason());
    }

    @PostMapping("/users/{id}/unblock")
    public AdminUserItem unblockUser(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id
    ) {
        return users.unblock(admin.userId(), id);
    }

    @GetMapping("/quarantine")
    public AdminQuarantinePageResponse quarantine(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return queries.quarantine(status, limit, offset);
    }

    @PostMapping("/quarantine/{id}/purge")
    public ResponseEntity<QuarantinePurgeResponse> purgeQuarantine(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(quarantine.purge(admin.userId(), id));
    }

    @GetMapping("/audit")
    public AdminAuditPageResponse audit(
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return queries.audit(limit, offset);
    }

    @GetMapping("/launch-readiness")
    public LaunchReadinessResponse launchReadiness() {
        return readiness.report();
    }

    @PostMapping("/places/import")
    public ResponseEntity<PlaceImportResponse> importPlaces(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @RequestBody PlaceImportRequest request
    ) {
        return ResponseEntity.ok(placeImports.importPlaces(admin.userId(), request));
    }
}
