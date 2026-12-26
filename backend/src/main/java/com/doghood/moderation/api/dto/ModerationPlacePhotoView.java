package com.doghood.moderation.api.dto;

import com.doghood.placephotos.api.dto.PlacePhotoResponse;

import java.util.UUID;

public record ModerationPlacePhotoView(
        UUID photoId,
        UUID placeId,
        String placeName,
        PlacePhotoResponse photo
) {
}
