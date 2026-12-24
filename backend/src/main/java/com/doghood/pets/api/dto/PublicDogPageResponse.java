package com.doghood.pets.api.dto;

import java.util.List;

public record PublicDogPageResponse(
        List<PublicDogResponse> items,
        long total,
        int limit,
        int offset
) {
}
