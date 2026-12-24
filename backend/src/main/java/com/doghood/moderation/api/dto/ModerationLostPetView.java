package com.doghood.moderation.api.dto;

import com.doghood.lostpets.domain.LostPetReportType;
import com.doghood.pets.api.dto.DogPhotoResponse;

import java.util.UUID;

public record ModerationLostPetView(
        UUID reportId,
        LostPetReportType reportType,
        String petName,
        String description,
        String approximateArea,
        Double approxLat,
        Double approxLon,
        String cityName,
        DogPhotoResponse photo
) {
}
