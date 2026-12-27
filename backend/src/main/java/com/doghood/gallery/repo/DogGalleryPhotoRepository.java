package com.doghood.gallery.repo;

import com.doghood.gallery.domain.DogGalleryPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DogGalleryPhotoRepository extends JpaRepository<DogGalleryPhoto, UUID> {

    List<DogGalleryPhoto> findAllByDogIdOrderByCapturedOnDescCreatedAtDescIdDesc(UUID dogId);

    Optional<DogGalleryPhoto> findByIdAndDogId(UUID id, UUID dogId);

    List<DogGalleryPhoto> findAllByDogId(UUID dogId);
}
