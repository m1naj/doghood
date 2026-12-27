package com.doghood.health.repo;

import com.doghood.health.domain.MedicalAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MedicalAlertRepository extends JpaRepository<MedicalAlert, UUID> {

    List<MedicalAlert> findAllByDogIdOrderByCreatedAtDescIdDesc(UUID dogId);

    Optional<MedicalAlert> findByIdAndDogId(UUID id, UUID dogId);
}
