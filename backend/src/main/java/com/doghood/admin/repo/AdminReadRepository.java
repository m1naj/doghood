package com.doghood.admin.repo;

import com.doghood.admin.api.dto.AdminAppealItem;
import com.doghood.admin.api.dto.AdminAppealPageResponse;
import com.doghood.admin.api.dto.AdminAuditItem;
import com.doghood.admin.api.dto.AdminAuditPageResponse;
import com.doghood.admin.api.dto.AdminOverviewResponse;
import com.doghood.admin.api.dto.AdminPublicationItem;
import com.doghood.admin.api.dto.AdminPublicationPageResponse;
import com.doghood.admin.api.dto.AdminQuarantineItem;
import com.doghood.admin.api.dto.AdminQuarantinePageResponse;
import com.doghood.admin.api.dto.AdminReportItem;
import com.doghood.admin.api.dto.AdminReportPageResponse;
import com.doghood.admin.api.dto.AdminUserItem;
import com.doghood.admin.api.dto.AdminUserPageResponse;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.common.security.UserRole;
import com.doghood.filesecurity.domain.QuarantineStatus;
import com.doghood.moderation.domain.AppealStatus;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.reports.domain.ReportReason;
import com.doghood.reports.domain.ReportStatus;
import com.doghood.reports.domain.ReportTargetType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Read-only admin panel projections. Cross-table reads live here (read model);
 * every admin write goes through the owning service/port.
 */
@Repository
public class AdminReadRepository {

    private static final String PUBLICATIONS_BASE = """
            SELECT * FROM (
                SELECT 'PLACE_SUGGESTION'::varchar AS type, s.id AS id,
                       CASE s.status
                           WHEN 'PENDING' THEN 'PENDING'
                           WHEN 'APPROVED' THEN 'PUBLISHED'
                           ELSE 'REJECTED'
                       END AS state,
                       s.status AS status,
                       u.email AS author_email,
                       p.name AS title,
                       p.address AS preview,
                       s.created_at, s.moderated_at,
                       CASE WHEN s.status = 'APPROVED' THEN coalesce(s.moderated_at, s.created_at) ELSE NULL END AS published_at,
                       s.rejection_reason, s.rejection_comment
                FROM place_suggestions s
                JOIN places p ON p.id = s.place_id
                JOIN app_users u ON u.id = s.suggested_by
                UNION ALL
                SELECT 'PLACE_REVIEW'::varchar, r.id,
                       CASE r.moderation_status
                           WHEN 'NEEDS_REVIEW' THEN 'PENDING'
                           WHEN 'PUBLISHED' THEN 'PUBLISHED'
                           ELSE 'REJECTED'
                       END,
                       r.moderation_status,
                       u.email,
                       p.name,
                       r.rating || ' из 5 · ' || r.text,
                       r.created_at, r.moderated_at,
                       CASE WHEN r.moderation_status = 'PUBLISHED' THEN r.moderated_at ELSE NULL END,
                       r.rejection_reason, r.rejection_comment
                FROM place_reviews r
                JOIN places p ON p.id = r.place_id
                JOIN app_users u ON u.id = r.user_id
                UNION ALL
                SELECT 'PLACE_COMMENT'::varchar, pc.id,
                       CASE pc.moderation_status
                           WHEN 'NEEDS_REVIEW' THEN 'PENDING'
                           WHEN 'PUBLISHED' THEN 'PUBLISHED'
                           ELSE 'REJECTED'
                       END,
                       pc.moderation_status,
                       u.email,
                       coalesce(p.name, 'Место') || ' · комментарий к месту',
                       pc.body,
                       pc.created_at, pc.moderated_at, pc.published_at,
                       pc.rejection_reason, pc.rejection_comment
                FROM place_comments pc
                JOIN places p ON p.id = pc.place_id
                JOIN app_users u ON u.id = pc.author_id
                UNION ALL
                SELECT 'PLACE_PHOTO'::varchar, pp.id,
                       CASE pp.moderation_status
                           WHEN 'NEEDS_REVIEW' THEN 'PENDING'
                           WHEN 'PUBLISHED' THEN 'PUBLISHED'
                           ELSE 'REJECTED'
                       END,
                       pp.moderation_status,
                       u.email,
                       p.name || ' · фото места',
                       'Фото места · ' || pp.mime_type || ' · ' || pp.size_bytes || ' байт',
                       pp.created_at, pp.moderated_at, pp.published_at,
                       pp.rejection_reason, pp.rejection_comment
                FROM place_photos pp
                JOIN places p ON p.id = pp.place_id
                JOIN app_users u ON u.id = pp.author_id
                UNION ALL
                SELECT 'LOST_PET_REPORT'::varchar, l.id,
                       CASE l.status
                           WHEN 'NEEDS_REVIEW' THEN 'PENDING'
                           WHEN 'REJECTED' THEN 'REJECTED'
                           ELSE 'PUBLISHED'
                       END,
                       l.status,
                       u.email,
                       CASE l.report_type WHEN 'LOST' THEN 'Пропала собака' ELSE 'Найдена собака' END
                           || CASE WHEN l.pet_name IS NOT NULL THEN ' · ' || l.pet_name ELSE '' END,
                       coalesce(c.name, 'Город не указан') || ' · ' || l.approximate_area
                           || ' · ' || l.description,
                       l.created_at, l.moderated_at, l.published_at,
                       l.rejection_reason, l.rejection_comment
                FROM lost_pet_reports l
                JOIN cities c ON c.id = l.city_id
                JOIN app_users u ON u.id = l.author_id
                UNION ALL
                SELECT 'COMMUNITY_POST'::varchar, cp.id,
                       CASE cp.status
                           WHEN 'NEEDS_REVIEW' THEN 'PENDING'
                           WHEN 'PUBLISHED' THEN 'PUBLISHED'
                           ELSE 'REJECTED'
                       END,
                       cp.status,
                       u.email,
                       coalesce(c.name, 'Город не указан') || ' · публикация сообщества',
                       cp.body,
                       cp.created_at, cp.moderated_at, cp.published_at,
                       cp.rejection_reason, cp.rejection_comment
                FROM community_posts cp
                JOIN cities c ON c.id = cp.city_id
                JOIN app_users u ON u.id = cp.author_id
                UNION ALL
                SELECT 'COMMUNITY_COMMENT'::varchar, cc.id,
                       CASE cc.status
                           WHEN 'NEEDS_REVIEW' THEN 'PENDING'
                           WHEN 'PUBLISHED' THEN 'PUBLISHED'
                           ELSE 'REJECTED'
                       END,
                       cc.status,
                       u.email,
                       coalesce(c.name, 'Город не указан') || ' · комментарий к публикации',
                       cc.body,
                       cc.created_at, cc.moderated_at, cc.published_at,
                       cc.rejection_reason, cc.rejection_comment
                FROM community_comments cc
                JOIN community_posts cp ON cp.id = cc.post_id
                JOIN cities c ON c.id = cp.city_id
                JOIN app_users u ON u.id = cc.author_id
            ) pub
            """;

    private static final String REPORTS_BASE = """
            SELECT r.id, r.reporter_id, r.target_type, r.target_id, r.reason, r.comment, r.status,
                   r.created_at, r.resolved_at, r.resolution_note,
                   reporter.email AS reporter_email,
                   CASE WHEN resolver.deleted_at IS NULL THEN resolver.email ELSE NULL END AS resolved_by_email,
                   CASE r.target_type
                       WHEN 'PLACE_REVIEW' THEN (
                           SELECT p.name FROM place_reviews pr JOIN places p ON p.id = pr.place_id
                           WHERE pr.id = r.target_id)
                       WHEN 'PLACE_COMMENT' THEN (
                           SELECT 'Комментарий к месту' FROM place_comments pc WHERE pc.id = r.target_id)
                       WHEN 'LOST_PET_REPORT' THEN (
                           SELECT 'Объявление о потеряшке' FROM lost_pet_reports lr WHERE lr.id = r.target_id)
                       WHEN 'COMMUNITY_POST' THEN (
                           SELECT 'Публикация сообщества' FROM community_posts cp WHERE cp.id = r.target_id)
                       WHEN 'PUBLIC_DOG_CARD' THEN (
                           SELECT 'Публичная карточка собаки' FROM dogs d WHERE d.id = r.target_id)
                       WHEN 'COMMUNITY_COMMENT' THEN (
                           SELECT 'Комментарий сообщества' FROM community_comments cc WHERE cc.id = r.target_id)
                   END AS target_title,
                   CASE r.target_type
                       WHEN 'PLACE_REVIEW' THEN (
                           SELECT pr.rating || ' из 5 · ' || pr.text FROM place_reviews pr WHERE pr.id = r.target_id)
                       WHEN 'PLACE_COMMENT' THEN (
                           SELECT pc.body FROM place_comments pc WHERE pc.id = r.target_id)
                       WHEN 'LOST_PET_REPORT' THEN (
                           SELECT coalesce(lr.pet_name, 'Кличка не указана') || ' · ' || lr.description
                           FROM lost_pet_reports lr WHERE lr.id = r.target_id)
                       WHEN 'COMMUNITY_POST' THEN (
                           SELECT cp.body FROM community_posts cp WHERE cp.id = r.target_id)
                       WHEN 'PUBLIC_DOG_CARD' THEN (
                           SELECT d.name || coalesce(' · ' || d.breed, '')
                           FROM dogs d WHERE d.id = r.target_id)
                       WHEN 'COMMUNITY_COMMENT' THEN (
                           SELECT cc.body FROM community_comments cc WHERE cc.id = r.target_id)
                   END AS target_preview,
                   CASE r.target_type
                       WHEN 'PLACE_REVIEW' THEN (
                           SELECT CASE WHEN au.deleted_at IS NULL THEN au.email ELSE NULL END
                           FROM place_reviews pr JOIN app_users au ON au.id = pr.user_id
                           WHERE pr.id = r.target_id)
                       WHEN 'PLACE_COMMENT' THEN (
                           SELECT CASE WHEN au.deleted_at IS NULL THEN au.email ELSE NULL END
                           FROM place_comments pc JOIN app_users au ON au.id = pc.author_id
                           WHERE pc.id = r.target_id)
                       WHEN 'LOST_PET_REPORT' THEN (
                           SELECT CASE WHEN au.deleted_at IS NULL THEN au.email ELSE NULL END
                           FROM lost_pet_reports lr JOIN app_users au ON au.id = lr.author_id
                           WHERE lr.id = r.target_id)
                       WHEN 'COMMUNITY_POST' THEN (
                           SELECT CASE WHEN au.deleted_at IS NULL THEN au.email ELSE NULL END
                           FROM community_posts cp JOIN app_users au ON au.id = cp.author_id
                           WHERE cp.id = r.target_id)
                       WHEN 'PUBLIC_DOG_CARD' THEN (
                           SELECT CASE WHEN au.deleted_at IS NULL THEN au.email ELSE NULL END
                           FROM dogs d JOIN app_users au ON au.id = d.owner_id
                           WHERE d.id = r.target_id)
                       WHEN 'COMMUNITY_COMMENT' THEN (
                           SELECT CASE WHEN au.deleted_at IS NULL THEN au.email ELSE NULL END
                           FROM community_comments cc JOIN app_users au ON au.id = cc.author_id
                           WHERE cc.id = r.target_id)
                   END AS target_author_email
            FROM content_reports r
            JOIN app_users reporter ON reporter.id = r.reporter_id
            LEFT JOIN app_users resolver ON resolver.id = r.resolved_by
            """;

    private static final String APPEALS_BASE = """
            SELECT a.id, a.target_type, a.target_id, a.appellant_id, a.status, a.text,
                   a.created_at, a.decided_at, a.decision_note,
                   appellant.email AS appellant_email,
                   CASE WHEN decider.deleted_at IS NULL THEN decider.email ELSE NULL END AS decided_by_email,
                   CASE a.target_type
                       WHEN 'PLACE_SUGGESTION' THEN (
                           SELECT p.name FROM place_suggestions ps JOIN places p ON p.id = ps.place_id
                           WHERE ps.id = a.target_id)
                       WHEN 'PLACE_REVIEW' THEN (
                           SELECT p.name FROM place_reviews pr JOIN places p ON p.id = pr.place_id
                           WHERE pr.id = a.target_id)
                       WHEN 'PLACE_COMMENT' THEN (
                           SELECT 'Комментарий к месту' FROM place_comments pc WHERE pc.id = a.target_id)
                       WHEN 'PLACE_PHOTO' THEN (
                           SELECT 'Фото места' FROM place_photos pp WHERE pp.id = a.target_id)
                       WHEN 'LOST_PET_REPORT' THEN (
                           SELECT 'Объявление о потеряшке' FROM lost_pet_reports lr WHERE lr.id = a.target_id)
                       WHEN 'COMMUNITY_POST' THEN (
                           SELECT 'Публикация сообщества' FROM community_posts cp WHERE cp.id = a.target_id)
                       WHEN 'COMMUNITY_COMMENT' THEN (
                           SELECT 'Комментарий сообщества' FROM community_comments cc WHERE cc.id = a.target_id)
                   END AS target_title,
                   CASE a.target_type
                       WHEN 'PLACE_SUGGESTION' THEN (
                           SELECT p.address FROM place_suggestions ps JOIN places p ON p.id = ps.place_id
                           WHERE ps.id = a.target_id)
                       WHEN 'PLACE_REVIEW' THEN (
                           SELECT pr.rating || ' из 5 · ' || pr.text FROM place_reviews pr
                           WHERE pr.id = a.target_id)
                       WHEN 'PLACE_COMMENT' THEN (
                           SELECT pc.body FROM place_comments pc WHERE pc.id = a.target_id)
                       WHEN 'PLACE_PHOTO' THEN (
                           SELECT coalesce(p.name, 'Место') || ' · ' || pp.mime_type
                           FROM place_photos pp JOIN places p ON p.id = pp.place_id
                           WHERE pp.id = a.target_id)
                       WHEN 'LOST_PET_REPORT' THEN (
                           SELECT coalesce(lr.pet_name, 'Кличка не указана') || ' · ' || lr.description
                           FROM lost_pet_reports lr WHERE lr.id = a.target_id)
                       WHEN 'COMMUNITY_POST' THEN (
                           SELECT cp.body FROM community_posts cp WHERE cp.id = a.target_id)
                       WHEN 'COMMUNITY_COMMENT' THEN (
                           SELECT cc.body FROM community_comments cc WHERE cc.id = a.target_id)
                   END AS target_preview
            FROM moderation_appeals a
            JOIN app_users appellant ON appellant.id = a.appellant_id
            LEFT JOIN app_users decider ON decider.id = a.decided_by
            """;

    private static final String USERS_FROM = """
            FROM app_users u
            LEFT JOIN app_users blocker ON blocker.id = u.blocked_by
            """;

    private static final String AUDIT_FROM = """
            FROM moderation_actions a
            JOIN app_users actor ON actor.id = a.moderator_id
            """;

    private final JdbcTemplate jdbc;

    public AdminReadRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public AdminOverviewResponse overview(Instant overdueThreshold) {
        long pending = count("""
                SELECT (SELECT count(*) FROM place_suggestions WHERE status = 'PENDING')
                     + (SELECT count(*) FROM place_reviews WHERE moderation_status = 'NEEDS_REVIEW')
                     + (SELECT count(*) FROM place_comments WHERE moderation_status = 'NEEDS_REVIEW')
                     + (SELECT count(*) FROM place_photos WHERE moderation_status = 'NEEDS_REVIEW')
                     + (SELECT count(*) FROM lost_pet_reports WHERE status = 'NEEDS_REVIEW')
                     + (SELECT count(*) FROM community_posts WHERE status = 'NEEDS_REVIEW')
                     + (SELECT count(*) FROM community_comments WHERE status = 'NEEDS_REVIEW')
                """);
        long overdue = count("""
                SELECT (SELECT count(*) FROM place_suggestions WHERE status = 'PENDING' AND created_at < ?)
                     + (SELECT count(*) FROM place_reviews WHERE moderation_status = 'NEEDS_REVIEW' AND created_at < ?)
                     + (SELECT count(*) FROM place_comments WHERE moderation_status = 'NEEDS_REVIEW' AND created_at < ?)
                     + (SELECT count(*) FROM place_photos WHERE moderation_status = 'NEEDS_REVIEW' AND created_at < ?)
                     + (SELECT count(*) FROM lost_pet_reports WHERE status = 'NEEDS_REVIEW' AND created_at < ?)
                     + (SELECT count(*) FROM community_posts WHERE status = 'NEEDS_REVIEW' AND created_at < ?)
                     + (SELECT count(*) FROM community_comments WHERE status = 'NEEDS_REVIEW' AND created_at < ?)
                """, Timestamp.from(overdueThreshold), Timestamp.from(overdueThreshold),
                Timestamp.from(overdueThreshold), Timestamp.from(overdueThreshold),
                Timestamp.from(overdueThreshold), Timestamp.from(overdueThreshold),
                Timestamp.from(overdueThreshold));
        long openReports = count("SELECT count(*) FROM content_reports WHERE status = 'OPEN'");
        long submittedAppeals = count("SELECT count(*) FROM moderation_appeals WHERE status = 'SUBMITTED'");
        long blockedUsers = count("SELECT count(*) FROM app_users WHERE enabled = false AND deleted_at IS NULL");
        long quarantinedFiles = count("SELECT count(*) FROM quarantined_files WHERE status = 'QUARANTINED'");
        return new AdminOverviewResponse(
                pending, overdue, openReports, submittedAppeals, blockedUsers, quarantinedFiles);
    }

    public AdminPublicationPageResponse publications(
            String type,
            String state,
            int limit,
            int offset,
            Duration sla,
            Instant now
    ) {
        StringBuilder where = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (type != null) {
            where.append(where.length() == 0 ? " WHERE " : " AND ").append("pub.type = ?");
            args.add(type);
        }
        if (state != null) {
            where.append(where.length() == 0 ? " WHERE " : " AND ").append("pub.state = ?");
            args.add(state);
        }
        long total = count("SELECT count(*) FROM (" + PUBLICATIONS_BASE + ") pub" + where, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        RowMapper<AdminPublicationItem> mapper = (row, rowNum) -> {
            Instant createdAt = instant(row, "created_at");
            String stateValue = row.getString("state");
            Instant slaDueAt = null;
            boolean overdue = false;
            if ("PENDING".equals(stateValue) && createdAt != null) {
                slaDueAt = createdAt.plus(sla).truncatedTo(ChronoUnit.MICROS);
                overdue = now.isAfter(slaDueAt);
            }
            String rejectionRaw = row.getString("rejection_reason");
            return new AdminPublicationItem(
                    uuid(row, "id"),
                    ModerationTargetType.valueOf(row.getString("type")),
                    stateValue,
                    row.getString("status"),
                    row.getString("title"),
                    row.getString("preview"),
                    row.getString("author_email"),
                    createdAt,
                    instant(row, "moderated_at"),
                    instant(row, "published_at"),
                    rejectionRaw == null ? null : ModerationRejectionReason.valueOf(rejectionRaw),
                    row.getString("rejection_comment"),
                    slaDueAt,
                    overdue
            );
        };
        List<AdminPublicationItem> items = jdbc.query(
                "SELECT pub.* FROM (" + PUBLICATIONS_BASE + ") pub" + where
                        + " ORDER BY pub.created_at DESC, pub.id DESC LIMIT ? OFFSET ?",
                mapper,
                pageArgs.toArray()
        );
        return new AdminPublicationPageResponse(items, total, limit, offset);
    }

    public AdminReportPageResponse reports(String status, int limit, int offset) {
        String where = status == null ? "" : " WHERE r.status = ?";
        String countWhere = status == null ? "" : " WHERE report_rows.status = ?";
        List<Object> args = new ArrayList<>();
        if (status != null) {
            args.add(status);
        }
        long total = count(
                "SELECT count(*) FROM (" + REPORTS_BASE + ") report_rows" + countWhere,
                args.toArray()
        );
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        RowMapper<AdminReportItem> mapper = (row, rowNum) -> new AdminReportItem(
                uuid(row, "id"),
                ReportTargetType.valueOf(row.getString("target_type")),
                uuid(row, "target_id"),
                row.getString("target_title"),
                row.getString("target_preview"),
                row.getString("target_author_email"),
                uuid(row, "reporter_id"),
                row.getString("reporter_email"),
                ReportReason.valueOf(row.getString("reason")),
                row.getString("comment"),
                ReportStatus.valueOf(row.getString("status")),
                instant(row, "created_at"),
                instant(row, "resolved_at"),
                row.getString("resolved_by_email"),
                row.getString("resolution_note")
        );
        List<AdminReportItem> items = jdbc.query(
                REPORTS_BASE + where + " ORDER BY r.created_at ASC, r.id ASC LIMIT ? OFFSET ?",
                mapper,
                pageArgs.toArray()
        );
        return new AdminReportPageResponse(items, total, limit, offset);
    }

    public AdminAppealPageResponse appeals(String status, int limit, int offset) {
        String where = status == null ? "" : " WHERE a.status = ?";
        String countWhere = status == null ? "" : " WHERE appeal_rows.status = ?";
        List<Object> args = new ArrayList<>();
        if (status != null) {
            args.add(status);
        }
        long total = count(
                "SELECT count(*) FROM (" + APPEALS_BASE + ") appeal_rows" + countWhere,
                args.toArray()
        );
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        RowMapper<AdminAppealItem> mapper = (row, rowNum) -> new AdminAppealItem(
                uuid(row, "id"),
                ModerationTargetType.valueOf(row.getString("target_type")),
                uuid(row, "target_id"),
                row.getString("target_title"),
                row.getString("target_preview"),
                uuid(row, "appellant_id"),
                row.getString("appellant_email"),
                AppealStatus.valueOf(row.getString("status")),
                row.getString("text"),
                instant(row, "created_at"),
                instant(row, "decided_at"),
                row.getString("decided_by_email"),
                row.getString("decision_note")
        );
        List<AdminAppealItem> items = jdbc.query(
                APPEALS_BASE + where + " ORDER BY a.created_at ASC, a.id ASC LIMIT ? OFFSET ?",
                mapper,
                pageArgs.toArray()
        );
        return new AdminAppealPageResponse(items, total, limit, offset);
    }

    public AdminUserPageResponse users(
            String emailQuery,
            String status,
            String role,
            int limit,
            int offset
    ) {
        StringBuilder where = new StringBuilder(" WHERE u.deleted_at IS NULL");
        List<Object> args = new ArrayList<>();
        if (emailQuery != null && !emailQuery.isBlank()) {
            where.append(" AND u.email ILIKE ? ESCAPE '\\'");
            args.add("%" + escapeLike(emailQuery.trim()) + "%");
        }
        if ("BLOCKED".equals(status)) {
            where.append(" AND u.enabled = false");
        } else if ("ACTIVE".equals(status)) {
            where.append(" AND u.enabled = true");
        }
        if (role != null) {
            where.append(" AND u.role = ?");
            args.add(role);
        }
        long total = count("SELECT count(*) " + USERS_FROM + where, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        RowMapper<AdminUserItem> mapper = (row, rowNum) -> {
            Instant verifiedAt = instant(row, "email_verified_at");
            UserRole userRole = UserRole.valueOf(row.getString("role"));
            boolean roleTrusted = userRole.canModerate();
            String trustedSourceRaw = row.getString("trusted_source");
            return new AdminUserItem(
                    uuid(row, "id"),
                    row.getString("email"),
                    userRole,
                    row.getBoolean("enabled"),
                    verifiedAt != null,
                    instant(row, "created_at"),
                    instant(row, "blocked_at"),
                    row.getString("blocked_by_email"),
                    row.getString("block_reason"),
                    instant(row, "phone_verified_at") != null,
                    roleTrusted || row.getBoolean("trusted_publisher"),
                    roleTrusted
                            ? com.doghood.identity.domain.TrustSource.ROLE
                            : trustedSourceRaw == null
                                    ? null
                                    : com.doghood.identity.domain.TrustSource.valueOf(trustedSourceRaw),
                    roleTrusted ? null : instant(row, "trusted_at")
            );
        };
        List<AdminUserItem> items = jdbc.query(
                "SELECT u.id, u.email, u.role, u.enabled, u.email_verified_at, u.created_at, "
                        + "u.blocked_at, u.block_reason, u.phone_verified_at, u.trusted_publisher, "
                        + "u.trusted_source, u.trusted_at, "
                        + "CASE WHEN blocker.deleted_at IS NULL THEN blocker.email ELSE NULL END AS blocked_by_email "
                        + USERS_FROM + where + " ORDER BY u.created_at DESC, u.id DESC LIMIT ? OFFSET ?",
                mapper,
                pageArgs.toArray()
        );
        return new AdminUserPageResponse(items, total, limit, offset);
    }

    public AdminQuarantinePageResponse quarantine(String status, int limit, int offset) {
        String where = status == null ? "" : " WHERE q.status = ?";
        List<Object> args = new ArrayList<>();
        if (status != null) {
            args.add(status);
        }
        String from = """
                FROM quarantined_files q
                JOIN app_users owner ON owner.id = q.owner_id
                LEFT JOIN app_users purger ON purger.id = q.purged_by
                """;
        long total = count("SELECT count(*) " + from + where, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        RowMapper<AdminQuarantineItem> mapper = (row, rowNum) -> new AdminQuarantineItem(
                uuid(row, "id"),
                uuid(row, "owner_id"),
                row.getString("owner_email"),
                uuid(row, "dog_id"),
                uuid(row, "lost_pet_report_id"),
                uuid(row, "community_post_id"),
                uuid(row, "avatar_user_id"),
                uuid(row, "community_comment_id"),
                uuid(row, "place_id"),
                row.getString("mime_type"),
                row.getLong("size_bytes"),
                row.getString("signature"),
                QuarantineStatus.valueOf(row.getString("status")),
                instant(row, "created_at"),
                instant(row, "purged_at"),
                row.getString("purged_by_email")
        );
        List<AdminQuarantineItem> items = jdbc.query(
                "SELECT q.id, q.owner_id, "
                        + "CASE WHEN owner.deleted_at IS NULL THEN owner.email ELSE NULL END AS owner_email, "
                        + "q.dog_id, q.lost_pet_report_id, q.community_post_id, q.avatar_user_id, q.community_comment_id, q.place_id, q.mime_type, q.size_bytes, q.signature, q.status, q.created_at, q.purged_at, "
                        + "CASE WHEN purger.deleted_at IS NULL THEN purger.email ELSE NULL END AS purged_by_email "
                        + from + where + " ORDER BY q.created_at ASC, q.id ASC LIMIT ? OFFSET ?",
                mapper,
                pageArgs.toArray()
        );
        return new AdminQuarantinePageResponse(items, total, limit, offset);
    }

    public AdminAuditPageResponse audit(int limit, int offset) {
        long total = count("SELECT count(*) FROM moderation_actions");
        RowMapper<AdminAuditItem> mapper = (row, rowNum) -> new AdminAuditItem(
                uuid(row, "id"),
                uuid(row, "moderator_id"),
                row.getString("actor_email"),
                UserRole.valueOf(row.getString("actor_role")),
                ModerationActionType.valueOf(row.getString("action")),
                ModerationTargetType.valueOf(row.getString("target_type")),
                uuid(row, "target_id"),
                row.getString("target_email"),
                row.getString("details"),
                instant(row, "created_at")
        );
        List<AdminAuditItem> items = jdbc.query(
                "SELECT a.id, a.moderator_id, "
                        + "CASE WHEN actor.deleted_at IS NULL THEN actor.email ELSE NULL END AS actor_email, "
                        + "actor.role AS actor_role, "
                        + "a.action, a.target_type, a.target_id, a.details, a.created_at, "
                        + "CASE WHEN a.target_type = 'USER' THEN "
                        + "(SELECT CASE WHEN tu.deleted_at IS NULL THEN tu.email ELSE NULL END "
                        + "FROM app_users tu WHERE tu.id = a.target_id) ELSE NULL END AS target_email "
                        + AUDIT_FROM + " ORDER BY a.created_at DESC, a.id DESC LIMIT ? OFFSET ?",
                mapper,
                limit,
                offset
        );
        return new AdminAuditPageResponse(items, total, limit, offset);
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static UUID uuid(ResultSet row, String column) throws SQLException {
        return row.getObject(column, UUID.class);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
