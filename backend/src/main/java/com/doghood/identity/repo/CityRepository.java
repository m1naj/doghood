package com.doghood.identity.repo;

import com.doghood.identity.domain.City;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CityRepository extends JpaRepository<City, UUID> {

    List<City> findByFeaturedOrderIsNotNullOrderByFeaturedOrderAsc();

    Optional<City> findByLaunchCityTrue();

    @Query(value = """
            SELECT * FROM cities
            WHERE name ILIKE :pattern ESCAPE '\\'
               OR region ILIKE :pattern ESCAPE '\\'
            ORDER BY featured_order ASC NULLS LAST, name ASC, id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<City> searchByNameOrRegion(@Param("pattern") String pattern, @Param("limit") int limit);
}
