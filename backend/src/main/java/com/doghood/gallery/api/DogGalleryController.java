package com.doghood.gallery.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.gallery.api.dto.GalleryPhotoResponse;
import com.doghood.gallery.service.DogGalleryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class DogGalleryController {

    private final DogGalleryService gallery;

    public DogGalleryController(DogGalleryService gallery) {
        this.gallery = gallery;
    }

    @GetMapping("/dogs/{dogId}/gallery")
    public List<GalleryPhotoResponse> list(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID dogId
    ) {
        return gallery.list(caller, dogId);
    }

    @PostMapping(
            value = "/dogs/{dogId}/gallery",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<GalleryPhotoResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID dogId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "caption", required = false) String caption,
            @RequestParam(value = "capturedOn", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate capturedOn
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gallery.upload(caller, dogId, file, caption, capturedOn));
    }

    @DeleteMapping("/dogs/{dogId}/gallery/{photoId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser caller,
            @PathVariable UUID dogId,
            @PathVariable UUID photoId
    ) {
        gallery.delete(caller, dogId, photoId);
        return ResponseEntity.noContent().build();
    }
}
