package com.doghood.placephotos.service;

import com.doghood.placephotos.api.dto.PlacePhotoResponse;

import java.time.Instant;
import java.util.UUID;

public record PlacePhotoModerationItem(
        UUID id,
        UUID placeId,
        Instant createdAt,
        PlacePhotoResponse photo
) {
}
