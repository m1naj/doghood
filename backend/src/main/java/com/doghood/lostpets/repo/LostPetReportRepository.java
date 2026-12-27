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

    @Query("""
            select report from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
            """)
    List<LostPetReport> findVisibleFeed(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(report) from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
            """)
    long countVisibleFeed(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    @Query("""
            select report from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.reportType = :reportType
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
            """)
    List<LostPetReport> findVisibleFeedByType(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("reportType") LostPetReportType reportType,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(report) from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.reportType = :reportType
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
            """)
    long countVisibleFeedByType(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("reportType") LostPetReportType reportType,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    @Query("""
            select report from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
              and (
                lower(coalesce(report.petName, '')) like :pattern escape '\\'
                or lower(report.description) like :pattern escape '\\'
                or lower(report.approximateArea) like :pattern escape '\\'
              )
            """)
    List<LostPetReport> findVisibleFeedByQuery(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            @Param("pattern") String pattern,
            Pageable pageable
    );

    @Query("""
            select count(report) from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
              and (
                lower(coalesce(report.petName, '')) like :pattern escape '\\'
                or lower(report.description) like :pattern escape '\\'
                or lower(report.approximateArea) like :pattern escape '\\'
              )
            """)
    long countVisibleFeedByQuery(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            @Param("pattern") String pattern
    );

    @Query("""
            select report from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.reportType = :reportType
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
              and (
                lower(coalesce(report.petName, '')) like :pattern escape '\\'
                or lower(report.description) like :pattern escape '\\'
                or lower(report.approximateArea) like :pattern escape '\\'
              )
            """)
    List<LostPetReport> findVisibleFeedByTypeAndQuery(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("reportType") LostPetReportType reportType,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            @Param("pattern") String pattern,
            Pageable pageable
    );

    @Query("""
            select count(report) from LostPetReport report
            where report.cityId = :cityId
              and report.status = :status
              and report.reportType = :reportType
              and report.expiresAt > :now
              and report.authorId not in :excludedAuthorIds
              and (
                lower(coalesce(report.petName, '')) like :pattern escape '\\'
                or lower(report.description) like :pattern escape '\\'
                or lower(report.approximateArea) like :pattern escape '\\'
              )
            """)
    long countVisibleFeedByTypeAndQuery(
            @Param("cityId") UUID cityId,
            @Param("status") LostPetReportStatus status,
            @Param("reportType") LostPetReportType reportType,
            @Param("now") Instant now,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            @Param("pattern") String pattern
    );
}
