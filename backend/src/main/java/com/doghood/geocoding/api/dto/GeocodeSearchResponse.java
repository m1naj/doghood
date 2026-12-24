package com.doghood.geocoding.api.dto;

import java.util.List;

public record GeocodeSearchResponse(
        List<GeocodeResultResponse> results
) {
}
