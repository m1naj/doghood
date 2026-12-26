package com.doghood.placephotos.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.placephotos.api.dto.PlacePhotoPageResponse;
import com.doghood.placephotos.api.dto.PlacePhotoResponse;
import com.doghood.placephotos.service.PlacePhotoService;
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

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/places")
public class PlacePhotoController {

    private final PlacePhotoService photos;

    public PlacePhotoController(PlacePhotoService photos) {
        this.photos = photos;
    }

    @GetMapping("/{placeId}/photos")
    public PlacePhotoPageResponse listPublished(
            @PathVariable UUID placeId,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        return photos.listPublished(placeId, limit, offset);
    }

    @GetMapping("/{placeId}/photos/mine")
    public List<PlacePhotoResponse> listMine(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID placeId
    ) {
        return photos.listMine(author.userId(), placeId);
    }

    @PostMapping(
            value = "/{placeId}/photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<PlacePhotoResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID placeId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(photos.upload(author, placeId, file));
    }

    @DeleteMapping("/{placeId}/photos/{photoId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID placeId,
            @PathVariable UUID photoId
    ) {
        photos.delete(author, placeId, photoId);
        return ResponseEntity.noContent().build();
    }
}
