package com.doghood.pets.repo;

import com.doghood.pets.domain.Dog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DogRepository extends JpaRepository<Dog, UUID> {

    List<Dog> findAllByOwnerIdOrderByCreatedAtDescNameAsc(UUID ownerId);

    Optional<Dog> findByIdAndOwnerId(UUID id, UUID ownerId);

    Optional<Dog> findByIdAndPublicProfileTrue(UUID id);
}
