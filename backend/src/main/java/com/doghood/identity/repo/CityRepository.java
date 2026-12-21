package com.doghood.identity.repo;

import com.doghood.identity.domain.City;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CityRepository extends JpaRepository<City, UUID> {

    List<City> findAllByOrderByNameAsc();
}
