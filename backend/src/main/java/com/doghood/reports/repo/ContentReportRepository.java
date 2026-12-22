package com.doghood.reports.repo;

import com.doghood.reports.domain.ContentReport;
import com.doghood.reports.domain.ReportTargetType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ContentReportRepository extends JpaRepository<ContentReport, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select report from ContentReport report where report.id = :id")
    Optional<ContentReport> findForUpdate(@Param("id") UUID id);

    boolean existsByReporterIdAndTargetTypeAndTargetId(
            UUID reporterId,
            ReportTargetType targetType,
            UUID targetId
    );
}
