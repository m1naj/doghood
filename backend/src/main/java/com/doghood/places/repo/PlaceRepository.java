package com.doghood.places.repo;

import com.doghood.places.domain.Place;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface PlaceRepository extends JpaRepository<Place, UUID> {

    /**
     * Exact duplicate check for place imports: same city, category, name and
     * address (trimmed by the caller, compared case-insensitively).
     */
    @Query("""
            select count(place) > 0 from Place place
            where place.cityId = :cityId
              and place.categoryId = :categoryId
              and lower(place.name) = lower(:name)
              and lower(place.address) = lower(:address)
            """)
    boolean existsDuplicateInCity(
            @Param("cityId") UUID cityId,
            @Param("categoryId") UUID categoryId,
            @Param("name") String name,
            @Param("address") String address
    );
}
