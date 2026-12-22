package com.doghood.places.api;

import com.doghood.places.api.dto.PlaceCategoryResponse;
import com.doghood.places.api.dto.PlaceDetailResponse;
import com.doghood.places.api.dto.PlaceSearchResponse;
import com.doghood.places.service.PlaceSearchCriteria;
import com.doghood.places.service.PlaceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/places")
public class PlaceController {

    private final PlaceService places;

    public PlaceController(PlaceService places) {
        this.places = places;
    }

    @GetMapping("/categories")
    public List<PlaceCategoryResponse> categories() {
        return places.listCategories();
    }

    @GetMapping("/nearby")
    public PlaceSearchResponse nearby(
            @RequestParam(required = false) String lat,
            @RequestParam(required = false) String lon,
            @RequestParam(required = false) String radiusMeters,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> attribute,
            @RequestParam(required = false) String onlyVerified,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String offset
    ) {
        PlaceSearchCriteria criteria = PlaceSearchCriteria.from(
                lat,
                lon,
                radiusMeters,
                category,
                q,
                attribute,
                onlyVerified,
                limit,
                offset
        );
        return places.search(criteria);
    }

    @GetMapping("/{id}")
    public PlaceDetailResponse get(@PathVariable UUID id) {
        return places.get(id);
    }
}
