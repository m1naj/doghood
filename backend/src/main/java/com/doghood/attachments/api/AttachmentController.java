package com.doghood.attachments.api;

import com.doghood.attachments.api.dto.AttachmentResponse;
import com.doghood.attachments.service.AttachmentService;
import com.doghood.common.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AttachmentController {

    private final AttachmentService attachments;

    public AttachmentController(AttachmentService attachments) {
        this.attachments = attachments;
    }

    @PostMapping(
            value = "/dogs/{dogId}/attachments",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<AttachmentResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID dogId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attachments.upload(owner, dogId, file));
    }

    @GetMapping("/attachments/{id}/download-url")
    public AttachmentResponse downloadUrl(
            @AuthenticationPrincipal AuthenticatedUser owner,
            @PathVariable UUID id
    ) {
        return attachments.getDownloadUrl(owner, id);
    }
}
