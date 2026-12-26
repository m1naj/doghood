package com.doghood.community.photo.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.community.photo.api.dto.CommunityCommentPhotoResponse;
import com.doghood.community.photo.service.CommunityCommentPhotoService;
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
@RequestMapping("/api/v1/community/comments")
public class CommunityCommentPhotoController {

    private final CommunityCommentPhotoService photos;

    public CommunityCommentPhotoController(CommunityCommentPhotoService photos) {
        this.photos = photos;
    }

    @PostMapping(
            value = "/{commentId}/photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<CommunityCommentPhotoResponse> upload(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID commentId,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(photos.upload(author, commentId, file));
    }

    @DeleteMapping("/{commentId}/photos/{photoId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal AuthenticatedUser author,
            @PathVariable UUID commentId,
            @PathVariable UUID photoId
    ) {
        photos.delete(author, commentId, photoId);
        return ResponseEntity.noContent().build();
    }
}
