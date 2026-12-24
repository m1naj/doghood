package com.doghood.geocoding.api;

import com.doghood.geocoding.api.dto.GeocodeSearchResponse;
import com.doghood.geocoding.service.GeocodingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/geo")
public class GeocodingController {

    private final GeocodingService geocoding;

    public GeocodingController(GeocodingService geocoding) {
        this.geocoding = geocoding;
    }

    @GetMapping("/search")
    public GeocodeSearchResponse search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cityId
    ) {
        return geocoding.search(q, cityId);
    }
}
