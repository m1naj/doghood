package com.doghood.account.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Complete machine-readable copy of the owner's account data. Never contains
 * password hashes, sessions, verification tokens, other users' personal data
 * or quarantined (rejected) uploads.
 */
public record AccountExportResponse(
        int exportVersion,
        Instant generatedAt,
        String notice,
        AccountInfo account,
        List<DogExport> dogs,
        List<AttachmentExport> attachments,
        List<HealthEventExport> healthEvents,
        List<MedicalAlertExport> medicalAlerts,
        List<GalleryPhotoExport> galleryPhotos,
        List<ReminderExport> reminders,
        List<PlaceSuggestionExport> placeSuggestions,
        List<PlaceReviewExport> placeReviews,
        List<PlaceCommentExport> placeComments,
        List<LostPetReportExport> lostPetReports,
        List<LostPetReportPhotoExport> lostPetReportPhotos,
        List<CommunityPostExport> communityPosts,
        List<CommunityPostPhotoExport> communityPostPhotos,
        List<CommunityCommentExport> communityComments,
        List<CommunityCommentPhotoExport> communityCommentPhotos,
        List<PlacePhotoExport> placePhotos,
        List<CommunityReactionExport> communityReactions,
        List<AppealExport> appeals,
        List<SubmittedReportExport> reportsSubmitted,
        List<BlockedAuthorExport> blockedAuthors,
        List<FollowingExport> authorFollowing,
        NotificationPreferencesExport notificationPreferences
) {

    public record ProfileAvatarExport(
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String downloadUrl,
            Instant downloadUrlExpiresAt
    ) {
    }

    public record FollowingExport(
            String username,
            String displayName
    ) {
    }

    public record ChannelPreference(boolean email, boolean push) {
    }

    public record NotificationPreferencesExport(
            ChannelPreference reminders,
            ChannelPreference lostPets,
            ChannelPreference moderation,
            ChannelPreference community
    ) {
    }

    public record AccountInfo(
            UUID id,
            String email,
            String username,
            String displayName,
            String bio,
            ProfileAvatarExport avatar,
            String role,
            boolean emailVerified,
            Instant createdAt,
            boolean onboardingCompleted,
            String locale,
            CityInfo city,
            String phone,
            boolean phoneVerified,
            boolean trustedPublisher,
            String trustedSource,
            Instant trustedAt
    ) {
    }

    public record CityInfo(
            UUID id,
            String name,
            String region,
            String countryCode,
            String timeZone,
            boolean demo,
            Double centerLat,
            Double centerLon
    ) {
    }

    public record DogExport(
            UUID id,
            String name,
            String breed,
            LocalDate birthDate,
            String sex,
            String notes,
            boolean publicProfile,
            UUID photoAttachmentId,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record AttachmentExport(
            UUID id,
            UUID dogId,
            String purpose,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String downloadUrl,
            Instant downloadUrlExpiresAt
    ) {
    }

    public record HealthEventExport(
            UUID id,
            UUID dogId,
            String type,
            LocalDate eventDate,
            String notes,
            BigDecimal weightKg,
            String clinicName,
            String vetName,
            String visitReason,
            String recommendations,
            BigDecimal costRub,
            String vaccineName,
            LocalDate nextDueDate,
            UUID attachmentId,
            Instant createdAt
    ) {
    }

    public record MedicalAlertExport(
            UUID id,
            UUID dogId,
            String kind,
            String title,
            String details,
            String severity,
            Instant createdAt
    ) {
    }

    public record GalleryPhotoExport(
            UUID id,
            UUID dogId,
            UUID attachmentId,
            String caption,
            LocalDate capturedOn,
            Instant createdAt
    ) {
    }

    public record ReminderExport(
            UUID id,
            UUID dogId,
            String title,
            Instant dueAt,
            String timeZone,
            String recurrence,
            String status,
            Instant createdAt,
            Instant updatedAt,
            List<ReminderCompletionExport> history
    ) {
    }

    public record ReminderCompletionExport(
            Instant dueAt,
            Instant completedAt,
            Instant nextDueAt
    ) {
    }

    public record PlaceSuggestionExport(
            UUID id,
            UUID placeId,
            String status,
            String name,
            String categorySlug,
            String categoryName,
            String address,
            double lat,
            double lon,
            Instant createdAt,
            Instant updatedAt,
            Instant moderatedAt,
            String rejectionReason,
            String rejectionComment
    ) {
    }

    public record PlaceReviewExport(
            UUID id,
            UUID placeId,
            String placeName,
            int rating,
            String text,
            String moderationStatus,
            Instant createdAt,
            Instant updatedAt,
            String rejectionReason,
            String rejectionComment
    ) {
    }

    public record PlaceCommentExport(
            UUID id,
            UUID placeId,
            String placeName,
            String body,
            String moderationStatus,
            Instant createdAt,
            Instant updatedAt,
            Instant publishedAt,
            Instant moderatedAt,
            String rejectionReason,
            String rejectionComment,
            boolean autoPublished
    ) {
    }

    public record LostPetReportExport(
            UUID id,
            UUID dogId,
            String reportType,
            String status,
            String petName,
            String description,
            String approximateArea,
            Double approxLat,
            Double approxLon,
            Instant eventAt,
            String contact,
            UUID cityId,
            String cityName,
            Instant createdAt,
            Instant updatedAt,
            Instant publishedAt,
            Instant expiresAt,
            Instant closedAt,
            Instant extendedAt,
            Instant moderatedAt,
            String rejectionReason,
            String rejectionComment
    ) {
    }

    public record LostPetReportPhotoExport(
            UUID reportId,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String downloadUrl,
            Instant downloadUrlExpiresAt
    ) {
    }

    public record CommunityPostExport(
            UUID id,
            String body,
            UUID cityId,
            String cityName,
            String status,
            Instant createdAt,
            Instant updatedAt,
            Instant publishedAt,
            Instant moderatedAt,
            String rejectionReason,
            String rejectionComment
    ) {
    }

    public record CommunityPostPhotoExport(
            UUID postId,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String downloadUrl,
            Instant downloadUrlExpiresAt
    ) {
    }

    public record CommunityCommentExport(
            UUID id,
            UUID postId,
            String body,
            String status,
            Instant createdAt,
            Instant updatedAt,
            Instant publishedAt,
            Instant moderatedAt,
            String rejectionReason,
            String rejectionComment,
            boolean autoPublished
    ) {
    }

    public record CommunityCommentPhotoExport(
            UUID commentId,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String downloadUrl,
            Instant downloadUrlExpiresAt
    ) {
    }

    public record PlacePhotoExport(
            UUID placeId,
            String mimeType,
            long sizeBytes,
            String moderationStatus,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String downloadUrl,
            Instant downloadUrlExpiresAt
    ) {
    }

    public record CommunityReactionExport(
            UUID id,
            String targetType,
            UUID targetId,
            String reaction,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record AppealExport(
            UUID id,
            String targetType,
            UUID targetId,
            String status,
            String text,
            Instant createdAt,
            Instant decidedAt,
            String decisionNote
    ) {
    }

    public record SubmittedReportExport(
            UUID id,
            String targetType,
            UUID targetId,
            String reason,
            String comment,
            String status,
            Instant createdAt,
            Instant resolvedAt,
            String resolutionNote
    ) {
    }

    /**
     * Own block record without the blocked user's id/email or the source post id.
     */
    public record BlockedAuthorExport(
            UUID id,
            String targetType,
            Instant createdAt
    ) {
    }
}
