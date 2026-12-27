package com.doghood.lostpets.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.lostpets.api.dto.LostPetReportPageResponse;
import com.doghood.lostpets.api.dto.LostPetReportRequest;
import com.doghood.lostpets.api.dto.LostPetReportResponse;
import com.doghood.lostpets.service.LostPetReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/lost-pet-reports")
public class LostPetReportController {

    private final LostPetReportService reports;

    public LostPetReportController(LostPetReportService reports) {
        this.reports = reports;
    }

    @PostMapping
    public ResponseEntity<LostPetReportResponse> create(
            @AuthenticationPrincipal AuthenticatedUser author,
            @Valid @RequestBody LostPetReportRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.create(author, request));
    }

    @GetMapping
    public LostPetReportPageResponse feed(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @RequestParam(required = false) String cityId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return reports.feed(viewer, cityId, type, q, limit, offset);
    }

    @GetMapping("/mine")
    public List<LostPetReportResponse> mine(@AuthenticationPrincipal AuthenticatedUser author) {
        return reports.listMine(author);
    }

    @GetMapping("/{id}")
    public LostPetReportResponse get(
            @AuthenticationPrincipal AuthenticatedUser viewer,
            @PathVariable UUID id
    ) {
        return reports.get(viewer, id);
    }

    @PostMapping("/{id}/close")
    public LostPetReportResponse close(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID id
    ) {
        return reports.close(author, id);
    }

    @PostMapping("/{id}/extend")
    public LostPetReportResponse extend(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID id
    ) {
        return reports.extend(author, id);
    }

    @PutMapping(
            value = "/{id}/photo",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public LostPetReportResponse uploadPhoto(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file
    ) {
        return reports.uploadPhoto(author, id, file);
    }

    @DeleteMapping("/{id}/photo")
    public ResponseEntity<Void> removePhoto(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID id
    ) {
        reports.removePhoto(author, id);
        return ResponseEntity.noContent().build();
    }
}
