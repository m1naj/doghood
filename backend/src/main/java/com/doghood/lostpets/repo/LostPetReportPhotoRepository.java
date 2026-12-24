package com.doghood.lostpets.repo;

import com.doghood.lostpets.domain.LostPetReportPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LostPetReportPhotoRepository extends JpaRepository<LostPetReportPhoto, UUID> {

    List<LostPetReportPhoto> findAllByReportIdIn(Collection<UUID> reportIds);
}
