package com.doghood.identity.api;

import com.doghood.identity.api.dto.CityResponse;
import com.doghood.identity.service.CityService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CityController {

    private final CityService cityService;

    public CityController(CityService cityService) {
        this.cityService = cityService;
    }

    @GetMapping("/cities")
    public List<CityResponse> listCities(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String limit
    ) {
        return cityService.list(q, limit);
    }
}
