package com.doghood.places.repo;

import com.doghood.places.domain.PlaceAttribute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PlaceAttributeRepository extends JpaRepository<PlaceAttribute, UUID> {

    List<PlaceAttribute> findAllByPlaceId(UUID placeId);

    List<PlaceAttribute> findAllByPlaceIdIn(Collection<UUID> placeIds);
}
