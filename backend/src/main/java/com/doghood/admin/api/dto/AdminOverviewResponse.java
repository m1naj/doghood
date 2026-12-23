package com.doghood.admin.api.dto;

public record AdminOverviewResponse(
        long pendingPublications,
        long overduePublications,
        long openReports,
        long submittedAppeals,
        long blockedUsers,
        long quarantinedFiles
) {
}
