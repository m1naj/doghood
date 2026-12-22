package com.doghood.places.repo;

import com.doghood.places.domain.PlaceCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlaceCategoryRepository extends JpaRepository<PlaceCategory, UUID> {

    List<PlaceCategory> findAllByOrderBySortOrderAsc();

    Optional<PlaceCategory> findBySlug(String slug);
}
