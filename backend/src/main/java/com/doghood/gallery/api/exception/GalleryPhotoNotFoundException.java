package com.doghood.gallery.api.exception;

import com.doghood.common.api.ApiException;
import org.springframework.http.HttpStatus;

public class GalleryPhotoNotFoundException extends ApiException {

    public GalleryPhotoNotFoundException() {
        super(HttpStatus.NOT_FOUND, "gallery_photo_not_found", "Gallery photo not found");
    }
}
