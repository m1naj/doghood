package com.doghood.lostpets.repo;

import com.doghood.lostpets.domain.LostPetReport;
import com.doghood.lostpets.domain.LostPetReportStatus;
import com.doghood.lostpets.domain.LostPetReportType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LostPetReportRepository extends JpaRepository<LostPetReport, UUID> {

    List<LostPetReport> findAllByAuthorIdOrderByCreatedAtDescIdDesc(UUID authorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select report from LostPetReport report where report.id = :id")
    Optional<LostPetReport> findForUpdate(@Param("id") UUID id);

    List<LostPetReport> findByCityIdAndStatusAndExpiresAtAfter(
            UUID cityId,
            LostPetReportStatus status,
            Instant now,
            Pageable pageable
    );

    long countByCityIdAndStatusAndExpiresAtAfter(
            UUID cityId,
            LostPetReportStatus status,
            Instant now
    );

    List<LostPetReport> findByCityIdAndStatusAndReportTypeAndExpiresAtAfter(
            UUID cityId,
            LostPetReportStatus status,
            LostPetReportType reportType,
            Instant now,
            Pageable pageable
    );

    long countByCityIdAndStatusAndReportTypeAndExpiresAtAfter(
            UUID cityId,
            LostPetReportStatus status,
            LostPetReportType reportType,
            Instant now
    );
}
