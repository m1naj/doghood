package com.doghood.admin.service;

import com.doghood.admin.api.dto.AdminAppealPageResponse;
import com.doghood.admin.api.dto.AdminAuditPageResponse;
import com.doghood.admin.api.dto.AdminOverviewResponse;
import com.doghood.admin.api.dto.AdminPublicationPageResponse;
import com.doghood.admin.api.dto.AdminQuarantinePageResponse;
import com.doghood.admin.api.dto.AdminReportPageResponse;
import com.doghood.admin.api.dto.AdminUserPageResponse;
import com.doghood.admin.api.exception.InvalidAdminFilterException;
import com.doghood.admin.domain.AdminPublicationState;
import com.doghood.admin.repo.AdminReadRepository;
import com.doghood.common.security.UserRole;
import com.doghood.filesecurity.domain.QuarantineStatus;
import com.doghood.moderation.domain.AppealStatus;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.reports.domain.ReportStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@Service
public class AdminQueryService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;
    private static final int MAX_OFFSET = 10_000;
    private static final int MAX_QUERY = 120;

    private final AdminReadRepository read;
    private final Duration slaDuration;

    public AdminQueryService(
            AdminReadRepository read,
            @Value("${doghood.moderation.sla-hours:24}") long slaHours
    ) {
        if (slaHours < 1 || slaHours > 168) {
            throw new IllegalArgumentException("doghood.moderation.sla-hours must be between 1 and 168");
        }
        this.read = read;
        this.slaDuration = Duration.ofHours(slaHours);
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse overview() {
        return read.overview(Instant.now().minus(slaDuration));
    }

    @Transactional(readOnly = true)
    public AdminPublicationPageResponse publications(
            String typeRaw,
            String stateRaw,
            String limitRaw,
            String offsetRaw
    ) {
        String type = null;
        if (typeRaw != null && !typeRaw.isBlank()) {
            ModerationTargetType parsed = parseEnum(ModerationTargetType.class, typeRaw);
            if (parsed != ModerationTargetType.PLACE_SUGGESTION
                    && parsed != ModerationTargetType.PLACE_REVIEW
                    && parsed != ModerationTargetType.PLACE_COMMENT
                    && parsed != ModerationTargetType.PLACE_PHOTO
                    && parsed != ModerationTargetType.LOST_PET_REPORT
                    && parsed != ModerationTargetType.COMMUNITY_POST
                    && parsed != ModerationTargetType.COMMUNITY_COMMENT) {
                throw new InvalidAdminFilterException();
            }
            type = parsed.name();
        }
        String state = null;
        if (stateRaw != null && !stateRaw.isBlank()) {
            state = parseEnum(AdminPublicationState.class, stateRaw).name();
        }
        int limit = parseLimit(limitRaw);
        int offset = parseOffset(offsetRaw);
        return read.publications(type, state, limit, offset, slaDuration, Instant.now());
    }

    @Transactional(readOnly = true)
    public AdminReportPageResponse reports(String statusRaw, String limitRaw, String offsetRaw) {
        String status = parseStatusFilter(statusRaw, ReportStatus.class, ReportStatus.OPEN);
        return read.reports(status, parseLimit(limitRaw), parseOffset(offsetRaw));
    }

    @Transactional(readOnly = true)
    public AdminAppealPageResponse appeals(String statusRaw, String limitRaw, String offsetRaw) {
        String status = parseStatusFilter(statusRaw, AppealStatus.class, AppealStatus.SUBMITTED);
        return read.appeals(status, parseLimit(limitRaw), parseOffset(offsetRaw));
    }

    @Transactional(readOnly = true)
    public AdminUserPageResponse users(
            String q,
            String statusRaw,
            String roleRaw,
            String limitRaw,
            String offsetRaw
    ) {
        String query = q == null ? null : q.trim();
        if (query != null && query.length() > MAX_QUERY) {
            throw new InvalidAdminFilterException();
        }
        String status = null;
        if (statusRaw != null && !statusRaw.isBlank() && !"ALL".equalsIgnoreCase(statusRaw.trim())) {
            String candidate = statusRaw.trim().toUpperCase(Locale.ROOT);
            if (!candidate.equals("ACTIVE") && !candidate.equals("BLOCKED")) {
                throw new InvalidAdminFilterException();
            }
            status = candidate;
        }
        UserRole role = null;
        if (roleRaw != null && !roleRaw.isBlank() && !"ALL".equalsIgnoreCase(roleRaw.trim())) {
            role = parseEnum(UserRole.class, roleRaw);
        }
        return read.users(query, status, role == null ? null : role.name(),
                parseLimit(limitRaw), parseOffset(offsetRaw));
    }

    @Transactional(readOnly = true)
    public AdminQuarantinePageResponse quarantine(String statusRaw, String limitRaw, String offsetRaw) {
        String status = parseStatusFilter(statusRaw, QuarantineStatus.class, QuarantineStatus.QUARANTINED);
        return read.quarantine(status, parseLimit(limitRaw), parseOffset(offsetRaw));
    }

    @Transactional(readOnly = true)
    public AdminAuditPageResponse audit(String limitRaw, String offsetRaw) {
        return read.audit(parseLimit(limitRaw), parseOffset(offsetRaw));
    }

    private static <E extends Enum<E>> String parseStatusFilter(
            String raw,
            Class<E> type,
            E defaultStatus
    ) {
        if (raw == null || raw.isBlank()) {
            return defaultStatus.name();
        }
        String trimmed = raw.trim();
        if ("ALL".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return parseEnum(type, trimmed).name();
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new InvalidAdminFilterException();
        }
    }

    private static int parseLimit(String raw) {
        if (raw == null) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > MAX_LIMIT) {
                throw new InvalidAdminFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidAdminFilterException();
        }
    }

    private static int parseOffset(String raw) {
        if (raw == null) {
            return 0;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > MAX_OFFSET) {
                throw new InvalidAdminFilterException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new InvalidAdminFilterException();
        }
    }
}
