package com.doghood.community.photo.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.photo.api.dto.CommunityPostPhotoResponse;
import com.doghood.community.photo.service.CommunityPostPhotoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/community/posts")
public class CommunityPostPhotoController {

    private final CommunityPostPhotoService photos;

    public CommunityPostPhotoController(CommunityPostPhotoService photos) {
        this.photos = photos;
    }

    @PostMapping(
            value = "/{postId}/photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<CommunityPostPhotoResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID postId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(photos.upload(author, postId, file));
    }

    @DeleteMapping("/{postId}/photos/{photoId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID postId,
            @PathVariable UUID photoId
    ) {
        photos.delete(author, postId, photoId);
        return ResponseEntity.noContent().build();
    }
}
