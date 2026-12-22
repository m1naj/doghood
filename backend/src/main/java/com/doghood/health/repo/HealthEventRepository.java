package com.doghood.health.repo;

import com.doghood.health.domain.HealthEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HealthEventRepository extends JpaRepository<HealthEvent, UUID> {

    List<HealthEvent> findAllByDogIdOrderByEventDateDescCreatedAtDesc(UUID dogId);

    Optional<HealthEvent> findByIdAndDogId(UUID id, UUID dogId);

    boolean existsByAttachmentId(UUID attachmentId);
}
