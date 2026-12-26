package com.doghood.places.service;

import com.doghood.places.api.dto.PlaceAttributeResponse;
import com.doghood.places.api.dto.PlaceCategoryResponse;
import com.doghood.places.api.dto.PlaceDetailResponse;
import com.doghood.places.api.dto.PlaceSearchResponse;
import com.doghood.places.api.dto.PlaceSummaryResponse;
import com.doghood.places.api.exception.InvalidPlaceFilterException;
import com.doghood.places.api.exception.PlaceNotFoundException;
import com.doghood.places.domain.Place;
import com.doghood.places.domain.PlaceAttribute;
import com.doghood.places.domain.PlaceCategory;
import com.doghood.places.repo.PlaceAttributeRepository;
import com.doghood.places.repo.PlaceCategoryRepository;
import com.doghood.places.repo.PlaceRepository;
import com.doghood.places.repo.PlaceSearchRepository;
import com.doghood.places.repo.PlaceSearchRepository.SearchHit;
import com.doghood.places.repo.PlaceSearchRepository.SearchPage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PlaceService {

    private static final Comparator<PlaceAttribute> ATTRIBUTE_ORDER =
            Comparator.comparingInt(attribute -> attribute.getAttributeKey().ordinal());

    private final PlaceRepository places;
    private final PlaceCategoryRepository categories;
    private final PlaceAttributeRepository attributes;
    private final PlaceSearchRepository search;
    private final boolean demoFixturesEnabled;

    public PlaceService(
            PlaceRepository places,
            PlaceCategoryRepository categories,
            PlaceAttributeRepository attributes,
            PlaceSearchRepository search,
            @Value("${doghood.places.demo-fixtures-enabled:true}") boolean demoFixturesEnabled
    ) {
        this.places = places;
        this.categories = categories;
        this.attributes = attributes;
        this.search = search;
        this.demoFixturesEnabled = demoFixturesEnabled;
    }

    @Transactional(readOnly = true)
    public List<PlaceCategoryResponse> listCategories() {
        return categories.findAllByOrderBySortOrderAsc().stream()
                .map(PlaceCategoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PlaceSearchResponse search(PlaceSearchCriteria criteria) {
        UUID categoryId = null;
        if (criteria.categorySlug() != null) {
            categoryId = categories.findBySlug(criteria.categorySlug())
                    .map(PlaceCategory::getId)
                    .orElseThrow(InvalidPlaceFilterException::new);
        }

        SearchPage page = search.search(criteria, categoryId, demoFixturesEnabled);
        if (page.hits().isEmpty()) {
            return new PlaceSearchResponse(List.of(), page.total(), criteria.limit(), criteria.offset());
        }

        List<UUID> ids = page.hits().stream().map(SearchHit::id).toList();
        Map<UUID, Place> placesById = places.findAllById(ids).stream()
                .collect(Collectors.toMap(Place::getId, Function.identity()));
        Map<UUID, PlaceCategory> categoriesById = categories.findAll().stream()
                .collect(Collectors.toMap(PlaceCategory::getId, Function.identity()));
        Map<UUID, List<PlaceAttribute>> attributesByPlace = attributes.findAllByPlaceIdIn(ids).stream()
                .collect(Collectors.groupingBy(PlaceAttribute::getPlaceId));

        List<PlaceSummaryResponse> items = page.hits().stream()
                .map(hit -> {
                    Place place = placesById.get(hit.id());
                    if (place == null) {
                        return null;
                    }
                    PlaceCategory category = categoriesById.get(place.getCategoryId());
                    if (category == null) {
                        return null;
                    }
                    return new PlaceSummaryResponse(
                            place.getId(),
                            PlaceCategoryResponse.from(category),
                            place.getName(),
                            place.getAddress(),
                            place.getLat(),
                            place.getLon(),
                            (int) Math.round(hit.distanceMeters()),
                            place.getVerificationStatus(),
                            place.isDemo(),
                            place.getLastVerifiedAt(),
                            attributeResponses(attributesByPlace.getOrDefault(place.getId(), List.of()))
                    );
                })
                .filter(java.util.Objects::nonNull)
                .toList();

        return new PlaceSearchResponse(items, page.total(), criteria.limit(), criteria.offset());
    }

    @Transactional(readOnly = true)
    public PlaceDetailResponse get(UUID placeId) {
        Place place = places.findById(placeId)
                .filter(candidate -> candidate.getVerificationStatus().isPubliclyVisible())
                .filter(candidate -> demoFixturesEnabled || !candidate.isDemo())
                .orElseThrow(PlaceNotFoundException::new);
        PlaceCategory category = categories.findById(place.getCategoryId())
                .orElseThrow(PlaceNotFoundException::new);
        List<PlaceAttribute> placeAttributes = attributes.findAllByPlaceId(placeId);

        return new PlaceDetailResponse(
                place.getId(),
                PlaceCategoryResponse.from(category),
                place.getName(),
                place.getAddress(),
                place.getLat(),
                place.getLon(),
                place.getDescription(),
                place.getVisitingRules(),
                place.getPhone(),
                place.getWebsite(),
                place.getOpeningHours(),
                place.getSource(),
                place.getSourceReference(),
                place.getSourceName(),
                place.getVerificationStatus(),
                place.isDemo(),
                place.getLastVerifiedAt(),
                attributeResponses(placeAttributes),
                place.getCreatedAt(),
                place.getUpdatedAt()
        );
    }

    /**
     * Resolves a publicly readable card for the reviews module. Hidden,
     * rejected and disabled demo rows keep the same 404 as missing cards.
     */
    @Transactional(readOnly = true)
    public PlaceReviewTarget getReviewTarget(UUID placeId) {
        Place place = places.findById(placeId)
                .filter(candidate -> candidate.getVerificationStatus().isPubliclyVisible())
                .filter(candidate -> demoFixturesEnabled || !candidate.isDemo())
                .orElseThrow(PlaceNotFoundException::new);
        return new PlaceReviewTarget(place.getId(), place.getName(), place.isDemo());
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> getPlaceNames(Collection<UUID> placeIds) {
        if (placeIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> result = new HashMap<>();
        for (Place place : places.findAllById(placeIds)) {
            result.put(place.getId(), place.getName());
        }
        return result;
    }

    private static List<PlaceAttributeResponse> attributeResponses(List<PlaceAttribute> placeAttributes) {
        return placeAttributes.stream()
                .sorted(ATTRIBUTE_ORDER)
                .map(PlaceAttributeResponse::from)
                .toList();
    }
}
