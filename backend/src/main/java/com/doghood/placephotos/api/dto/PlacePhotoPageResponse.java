package com.doghood.placephotos.api.dto;

import java.util.List;

public record PlacePhotoPageResponse(
        List<PlacePhotoResponse> items,
        long total,
        int limit,
        int offset
) {
}
