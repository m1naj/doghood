package com.doghood.lostpets.api.dto;

import java.util.List;

public record LostPetReportPageResponse(
        List<LostPetReportResponse> items,
        long total,
        int limit,
        int offset
) {
}
