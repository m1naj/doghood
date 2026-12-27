package com.doghood.account.repo;

import com.doghood.account.api.exception.AccountNotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read-only projections for the owner's data export. Cross-table reads live
 * here; no API DTO contains storage keys or other users' personal data.
 */
@Repository
public class AccountExportRepository {

    public record CityRow(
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

    public record AccountRow(
            UUID id,
            String email,
            String username,
            String displayName,
            String bio,
            String avatarStorageKey,
            String avatarMimeType,
            Long avatarSizeBytes,
            Boolean avatarMetadataStripped,
            Instant avatarCreatedAt,
            Instant avatarAntivirusCheckedAt,
            String role,
            boolean emailVerified,
            Instant createdAt,
            boolean onboardingCompleted,
            String locale,
            CityRow city,
            String phoneE164,
            boolean phoneVerified,
            boolean trustedPublisher,
            String trustedSource,
            Instant trustedAt
    ) {
    }

    public record FollowingRow(
            String username,
            String displayName
    ) {
    }

    public record DogRow(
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

    public record AttachmentRow(
            UUID id,
            UUID dogId,
            String purpose,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String storageKey
    ) {
    }

    public record HealthEventRow(
            UUID id,
            UUID dogId,
            String type,
            LocalDate eventDate,
            String notes,
            Integer weightGrams,
            String clinicName,
            String vetName,
            String visitReason,
            String recommendations,
            java.math.BigDecimal costRub,
            String vaccineName,
            LocalDate nextDueDate,
            UUID attachmentId,
            Instant createdAt
    ) {
    }

    public record MedicalAlertRow(
            UUID id,
            UUID dogId,
            String kind,
            String title,
            String details,
            String severity,
            Instant createdAt
    ) {
    }

    public record GalleryPhotoRow(
            UUID id,
            UUID dogId,
            UUID attachmentId,
            String caption,
            LocalDate capturedOn,
            Instant createdAt
    ) {
    }

    public record ReminderRow(
            UUID id,
            UUID dogId,
            String title,
            Instant dueAt,
            String timeZone,
            String recurrence,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CompletionRow(
            UUID reminderId,
            Instant dueAt,
            Instant completedAt,
            Instant nextDueAt
    ) {
    }

    public record SuggestionRow(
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

    public record ReviewRow(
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

    public record PlaceCommentRow(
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

    public record LostPetRow(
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

    public record LostPetReportPhotoRow(
            UUID reportId,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String storageKey
    ) {
    }

    public record PostRow(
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

    public record CommunityPostPhotoRow(
            UUID postId,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String storageKey
    ) {
    }

    public record CommunityCommentPhotoRow(
            UUID commentId,
            String mimeType,
            long sizeBytes,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String storageKey
    ) {
    }

    public record PlacePhotoRow(
            UUID placeId,
            String mimeType,
            long sizeBytes,
            String moderationStatus,
            boolean metadataStripped,
            Instant createdAt,
            Instant antivirusCheckedAt,
            String storageKey
    ) {
    }

    public record CommentRow(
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

    public record ReactionRow(
            UUID id,
            String targetType,
            UUID targetId,
            String reaction,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record AppealRow(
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

    public record ReportRow(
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

    public record NotificationPreferenceRow(
            boolean remindersEmail,
            boolean remindersPush,
            boolean lostPetsEmail,
            boolean lostPetsPush,
            boolean moderationEmail,
            boolean moderationPush,
            boolean communityEmail,
            boolean communityPush
    ) {
    }

    public record BlockRow(
            UUID id,
            String targetType,
            Instant createdAt
    ) {
    }

    public record ExportData(
            AccountRow account,
            List<DogRow> dogs,
            List<AttachmentRow> attachments,
            List<HealthEventRow> healthEvents,
            List<MedicalAlertRow> medicalAlerts,
            List<GalleryPhotoRow> galleryPhotos,
            List<ReminderRow> reminders,
            List<CompletionRow> completions,
            List<SuggestionRow> suggestions,
            List<ReviewRow> reviews,
            List<PlaceCommentRow> placeComments,
            List<LostPetRow> lostPets,
            List<LostPetReportPhotoRow> lostPetReportPhotos,
            List<PostRow> posts,
            List<CommunityPostPhotoRow> communityPostPhotos,
            List<CommentRow> comments,
            List<CommunityCommentPhotoRow> communityCommentPhotos,
            List<PlacePhotoRow> placePhotos,
            List<ReactionRow> reactions,
            List<AppealRow> appeals,
            List<ReportRow> reports,
            List<BlockRow> blocks,
            List<FollowingRow> authorFollowing,
            NotificationPreferenceRow notificationPreferences
    ) {
    }

    private final JdbcTemplate jdbc;

    public AccountExportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ExportData load(UUID userId) {
        AccountRow account = jdbc.query("""
                SELECT u.id, u.email, u.role, u.email_verified_at, u.created_at,
                       p.locale, p.onboarding_completed_at,
                       p.username, p.display_name, p.bio,
                       pa.storage_key AS avatar_storage_key,
                       pa.mime_type AS avatar_mime_type,
                       pa.size_bytes AS avatar_size_bytes,
                       pa.metadata_stripped AS avatar_metadata_stripped,
                       pa.created_at AS avatar_created_at,
                       pa.antivirus_checked_at AS avatar_antivirus_checked_at,
                       c.id AS city_id, c.name AS city_name, c.region AS city_region,
                       c.country_code AS city_country_code, c.time_zone AS city_time_zone,
                       c.is_demo AS city_demo, c.center_lat AS city_center_lat,
                       c.center_lon AS city_center_lon,
                       u.phone_e164, u.phone_verified_at, u.trusted_publisher,
                       u.trusted_source, u.trusted_at
                FROM app_users u
                LEFT JOIN owner_profiles p ON p.user_id = u.id
                LEFT JOIN profile_avatars pa ON pa.user_id = u.id
                LEFT JOIN cities c ON c.id = p.city_id
                WHERE u.id = ? AND u.deleted_at IS NULL
                """, (row, rowNum) -> {
            UUID cityId = uuid(row, "city_id");
            CityRow city = cityId == null ? null : new CityRow(
                    cityId,
                    row.getString("city_name"),
                    row.getString("city_region"),
                    row.getString("city_country_code"),
                    row.getString("city_time_zone"),
                    row.getBoolean("city_demo"),
                    nullableDouble(row, "city_center_lat"),
                    nullableDouble(row, "city_center_lon")
            );
            return new AccountRow(
                    uuid(row, "id"),
                    row.getString("email"),
                    row.getString("username"),
                    row.getString("display_name"),
                    row.getString("bio"),
                    row.getString("avatar_storage_key"),
                    row.getString("avatar_mime_type"),
                    row.getObject("avatar_size_bytes", Long.class),
                    row.getObject("avatar_metadata_stripped", Boolean.class),
                    instant(row, "avatar_created_at"),
                    instant(row, "avatar_antivirus_checked_at"),
                    row.getString("role"),
                    instant(row, "email_verified_at") != null,
                    instant(row, "created_at"),
                    instant(row, "onboarding_completed_at") != null,
                    row.getString("locale"),
                    city,
                    row.getString("phone_e164"),
                    instant(row, "phone_verified_at") != null,
                    row.getBoolean("trusted_publisher"),
                    row.getString("trusted_source"),
                    instant(row, "trusted_at")
            );
        }, userId).stream().findFirst().orElseThrow(AccountNotFoundException::new);

        List<DogRow> dogs = jdbc.query("""
                SELECT id, name, breed, birth_date, sex, notes, public_profile,
                       photo_attachment_id, created_at, updated_at
                FROM dogs WHERE owner_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new DogRow(
                uuid(row, "id"),
                row.getString("name"),
                row.getString("breed"),
                row.getObject("birth_date", LocalDate.class),
                row.getString("sex"),
                row.getString("notes"),
                row.getBoolean("public_profile"),
                uuid(row, "photo_attachment_id"),
                instant(row, "created_at"),
                instant(row, "updated_at")
        ), userId);

        List<AttachmentRow> attachments = jdbc.query("""
                SELECT id, dog_id, purpose, mime_type, size_bytes, metadata_stripped,
                       created_at, antivirus_checked_at, storage_key
                FROM attachments WHERE owner_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new AttachmentRow(
                uuid(row, "id"),
                uuid(row, "dog_id"),
                row.getString("purpose"),
                row.getString("mime_type"),
                row.getLong("size_bytes"),
                row.getBoolean("metadata_stripped"),
                instant(row, "created_at"),
                instant(row, "antivirus_checked_at"),
                row.getString("storage_key")
        ), userId);

        List<HealthEventRow> healthEvents = jdbc.query("""
                SELECT h.id, h.dog_id, h.event_type, h.event_date, h.notes, h.weight_grams,
                       h.clinic_name, h.vet_name, h.visit_reason, h.recommendations,
                       h.cost_rub, h.vaccine_name, h.next_due_date,
                       h.attachment_id, h.created_at
                FROM health_events h JOIN dogs d ON d.id = h.dog_id
                WHERE d.owner_id = ? ORDER BY h.created_at ASC, h.id ASC
                """, (row, rowNum) -> new HealthEventRow(
                uuid(row, "id"),
                uuid(row, "dog_id"),
                row.getString("event_type"),
                row.getObject("event_date", LocalDate.class),
                row.getString("notes"),
                nullableInteger(row, "weight_grams"),
                row.getString("clinic_name"),
                row.getString("vet_name"),
                row.getString("visit_reason"),
                row.getString("recommendations"),
                row.getBigDecimal("cost_rub"),
                row.getString("vaccine_name"),
                row.getObject("next_due_date", LocalDate.class),
                uuid(row, "attachment_id"),
                instant(row, "created_at")
        ), userId);

        List<MedicalAlertRow> medicalAlerts = jdbc.query("""
                SELECT a.id, a.dog_id, a.kind, a.title, a.details, a.severity, a.created_at
                FROM dog_medical_alerts a JOIN dogs d ON d.id = a.dog_id
                WHERE d.owner_id = ? ORDER BY a.created_at ASC, a.id ASC
                """, (row, rowNum) -> new MedicalAlertRow(
                uuid(row, "id"),
                uuid(row, "dog_id"),
                row.getString("kind"),
                row.getString("title"),
                row.getString("details"),
                row.getString("severity"),
                instant(row, "created_at")
        ), userId);

        List<GalleryPhotoRow> galleryPhotos = jdbc.query("""
                SELECT g.id, g.dog_id, g.attachment_id, g.caption, g.captured_on, g.created_at
                FROM dog_gallery_photos g JOIN dogs d ON d.id = g.dog_id
                WHERE d.owner_id = ? ORDER BY g.created_at ASC, g.id ASC
                """, (row, rowNum) -> new GalleryPhotoRow(
                uuid(row, "id"),
                uuid(row, "dog_id"),
                uuid(row, "attachment_id"),
                row.getString("caption"),
                row.getObject("captured_on", LocalDate.class),
                instant(row, "created_at")
        ), userId);

        List<ReminderRow> reminders = jdbc.query("""
                SELECT r.id, r.dog_id, r.title, r.due_at, r.time_zone, r.recurrence,
                       r.status, r.created_at, r.updated_at
                FROM reminders r JOIN dogs d ON d.id = r.dog_id
                WHERE d.owner_id = ? ORDER BY r.created_at ASC, r.id ASC
                """, (row, rowNum) -> new ReminderRow(
                uuid(row, "id"),
                uuid(row, "dog_id"),
                row.getString("title"),
                instant(row, "due_at"),
                row.getString("time_zone"),
                row.getString("recurrence"),
                row.getString("status"),
                instant(row, "created_at"),
                instant(row, "updated_at")
        ), userId);

        List<CompletionRow> completions = jdbc.query("""
                SELECT c.reminder_id, c.due_at, c.completed_at, c.next_due_at
                FROM reminder_completions c
                JOIN reminders r ON r.id = c.reminder_id
                JOIN dogs d ON d.id = r.dog_id
                WHERE d.owner_id = ? ORDER BY c.completed_at ASC, c.id ASC
                """, (row, rowNum) -> new CompletionRow(
                uuid(row, "reminder_id"),
                instant(row, "due_at"),
                instant(row, "completed_at"),
                instant(row, "next_due_at")
        ), userId);

        List<SuggestionRow> suggestions = jdbc.query("""
                SELECT s.id, s.place_id, s.status, p.name, cat.slug AS category_slug,
                       cat.name AS category_name, p.address, p.lat, p.lon,
                       s.created_at, s.updated_at, s.moderated_at,
                       s.rejection_reason, s.rejection_comment
                FROM place_suggestions s
                JOIN places p ON p.id = s.place_id
                JOIN place_categories cat ON cat.id = p.category_id
                WHERE s.suggested_by = ? ORDER BY s.created_at ASC, s.id ASC
                """, (row, rowNum) -> new SuggestionRow(
                uuid(row, "id"),
                uuid(row, "place_id"),
                row.getString("status"),
                row.getString("name"),
                row.getString("category_slug"),
                row.getString("category_name"),
                row.getString("address"),
                row.getDouble("lat"),
                row.getDouble("lon"),
                instant(row, "created_at"),
                instant(row, "updated_at"),
                instant(row, "moderated_at"),
                row.getString("rejection_reason"),
                row.getString("rejection_comment")
        ), userId);

        List<ReviewRow> reviews = jdbc.query("""
                SELECT r.id, r.place_id, p.name AS place_name, r.rating, r.text,
                       r.moderation_status, r.created_at, r.updated_at,
                       r.rejection_reason, r.rejection_comment
                FROM place_reviews r JOIN places p ON p.id = r.place_id
                WHERE r.user_id = ? ORDER BY r.created_at ASC, r.id ASC
                """, (row, rowNum) -> new ReviewRow(
                uuid(row, "id"),
                uuid(row, "place_id"),
                row.getString("place_name"),
                row.getInt("rating"),
                row.getString("text"),
                row.getString("moderation_status"),
                instant(row, "created_at"),
                instant(row, "updated_at"),
                row.getString("rejection_reason"),
                row.getString("rejection_comment")
        ), userId);

        List<PlaceCommentRow> placeComments = jdbc.query("""
                SELECT pc.id, pc.place_id, p.name AS place_name, pc.body, pc.moderation_status,
                       pc.created_at, pc.updated_at, pc.published_at, pc.moderated_at,
                       pc.rejection_reason, pc.rejection_comment, pc.auto_published
                FROM place_comments pc JOIN places p ON p.id = pc.place_id
                WHERE pc.author_id = ? ORDER BY pc.created_at ASC, pc.id ASC
                """, (row, rowNum) -> new PlaceCommentRow(
                uuid(row, "id"),
                uuid(row, "place_id"),
                row.getString("place_name"),
                row.getString("body"),
                row.getString("moderation_status"),
                instant(row, "created_at"),
                instant(row, "updated_at"),
                instant(row, "published_at"),
                instant(row, "moderated_at"),
                row.getString("rejection_reason"),
                row.getString("rejection_comment"),
                row.getBoolean("auto_published")
        ), userId);

        List<LostPetRow> lostPets = jdbc.query("""
                SELECT l.id, l.dog_id, l.report_type, l.status, l.pet_name, l.description,
                       l.approximate_area, l.approx_lat, l.approx_lon, l.event_at, l.contact,
                       l.city_id, c.name AS city_name,
                       l.created_at, l.updated_at, l.published_at, l.expires_at, l.closed_at, l.extended_at,
                       l.moderated_at, l.rejection_reason, l.rejection_comment
                FROM lost_pet_reports l JOIN cities c ON c.id = l.city_id
                WHERE l.author_id = ? ORDER BY l.created_at ASC, l.id ASC
                """, (row, rowNum) -> new LostPetRow(
                uuid(row, "id"),
                uuid(row, "dog_id"),
                row.getString("report_type"),
                row.getString("status"),
                row.getString("pet_name"),
                row.getString("description"),
                row.getString("approximate_area"),
                nullableDouble(row, "approx_lat"),
                nullableDouble(row, "approx_lon"),
                instant(row, "event_at"),
                row.getString("contact"),
                uuid(row, "city_id"),
                row.getString("city_name"),
                instant(row, "created_at"),
                instant(row, "updated_at"),
                instant(row, "published_at"),
                instant(row, "expires_at"),
                instant(row, "closed_at"),
                instant(row, "extended_at"),
                instant(row, "moderated_at"),
                row.getString("rejection_reason"),
                row.getString("rejection_comment")
        ), userId);

        List<LostPetReportPhotoRow> lostPetReportPhotos = jdbc.query("""
                SELECT p.report_id, p.mime_type, p.size_bytes, p.metadata_stripped,
                       p.created_at, p.antivirus_checked_at, p.storage_key
                FROM lost_pet_report_photos p
                JOIN lost_pet_reports l ON l.id = p.report_id
                WHERE l.author_id = ? ORDER BY p.created_at ASC, p.report_id ASC
                """, (row, rowNum) -> new LostPetReportPhotoRow(
                uuid(row, "report_id"),
                row.getString("mime_type"),
                row.getLong("size_bytes"),
                row.getBoolean("metadata_stripped"),
                instant(row, "created_at"),
                instant(row, "antivirus_checked_at"),
                row.getString("storage_key")
        ), userId);

        List<PostRow> posts = jdbc.query("""
                SELECT p.id, p.body, p.city_id, c.name AS city_name, p.status,
                       p.created_at, p.updated_at, p.published_at, p.moderated_at,
                       p.rejection_reason, p.rejection_comment
                FROM community_posts p JOIN cities c ON c.id = p.city_id
                WHERE p.author_id = ? ORDER BY p.created_at ASC, p.id ASC
                """, (row, rowNum) -> new PostRow(
                uuid(row, "id"),
                row.getString("body"),
                uuid(row, "city_id"),
                row.getString("city_name"),
                row.getString("status"),
                instant(row, "created_at"),
                instant(row, "updated_at"),
                instant(row, "published_at"),
                instant(row, "moderated_at"),
                row.getString("rejection_reason"),
                row.getString("rejection_comment")
        ), userId);

        List<CommunityPostPhotoRow> communityPostPhotos = jdbc.query("""
                SELECT p.post_id, p.mime_type, p.size_bytes, p.metadata_stripped,
                       p.created_at, p.antivirus_checked_at, p.storage_key
                FROM community_post_photos p
                JOIN community_posts cp ON cp.id = p.post_id
                WHERE cp.author_id = ? ORDER BY p.created_at ASC, p.id ASC
                """, (row, rowNum) -> new CommunityPostPhotoRow(
                uuid(row, "post_id"),
                row.getString("mime_type"),
                row.getLong("size_bytes"),
                row.getBoolean("metadata_stripped"),
                instant(row, "created_at"),
                instant(row, "antivirus_checked_at"),
                row.getString("storage_key")
        ), userId);

        List<CommentRow> comments = jdbc.query("""
                SELECT id, post_id, body, status, created_at, updated_at, published_at,
                       moderated_at, rejection_reason, rejection_comment, auto_published
                FROM community_comments WHERE author_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new CommentRow(
                uuid(row, "id"),
                uuid(row, "post_id"),
                row.getString("body"),
                row.getString("status"),
                instant(row, "created_at"),
                instant(row, "updated_at"),
                instant(row, "published_at"),
                instant(row, "moderated_at"),
                row.getString("rejection_reason"),
                row.getString("rejection_comment"),
                row.getBoolean("auto_published")
        ), userId);

        List<CommunityCommentPhotoRow> communityCommentPhotos = jdbc.query("""
                SELECT p.comment_id, p.mime_type, p.size_bytes, p.metadata_stripped,
                       p.created_at, p.antivirus_checked_at, p.storage_key
                FROM community_comment_photos p
                JOIN community_comments c ON c.id = p.comment_id
                WHERE c.author_id = ? ORDER BY p.created_at ASC, p.id ASC
                """, (row, rowNum) -> new CommunityCommentPhotoRow(
                uuid(row, "comment_id"),
                row.getString("mime_type"),
                row.getLong("size_bytes"),
                row.getBoolean("metadata_stripped"),
                instant(row, "created_at"),
                instant(row, "antivirus_checked_at"),
                row.getString("storage_key")
        ), userId);

        List<PlacePhotoRow> placePhotos = jdbc.query("""
                SELECT place_id, mime_type, size_bytes, moderation_status, metadata_stripped,
                       created_at, antivirus_checked_at, storage_key
                FROM place_photos WHERE author_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new PlacePhotoRow(
                uuid(row, "place_id"),
                row.getString("mime_type"),
                row.getLong("size_bytes"),
                row.getString("moderation_status"),
                row.getBoolean("metadata_stripped"),
                instant(row, "created_at"),
                instant(row, "antivirus_checked_at"),
                row.getString("storage_key")
        ), userId);

        List<ReactionRow> reactions = jdbc.query("""
                SELECT id, target_type, target_id, reaction, created_at, updated_at
                FROM community_reactions WHERE user_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new ReactionRow(
                uuid(row, "id"),
                row.getString("target_type"),
                uuid(row, "target_id"),
                row.getString("reaction"),
                instant(row, "created_at"),
                instant(row, "updated_at")
        ), userId);

        List<AppealRow> appeals = jdbc.query("""
                SELECT id, target_type, target_id, status, text, created_at, decided_at, decision_note
                FROM moderation_appeals WHERE appellant_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new AppealRow(
                uuid(row, "id"),
                row.getString("target_type"),
                uuid(row, "target_id"),
                row.getString("status"),
                row.getString("text"),
                instant(row, "created_at"),
                instant(row, "decided_at"),
                row.getString("decision_note")
        ), userId);

        List<ReportRow> reports = jdbc.query("""
                SELECT id, target_type, target_id, reason, comment, status,
                       created_at, resolved_at, resolution_note
                FROM content_reports WHERE reporter_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new ReportRow(
                uuid(row, "id"),
                row.getString("target_type"),
                uuid(row, "target_id"),
                row.getString("reason"),
                row.getString("comment"),
                row.getString("status"),
                instant(row, "created_at"),
                instant(row, "resolved_at"),
                row.getString("resolution_note")
        ), userId);

        List<BlockRow> blocks = jdbc.query("""
                SELECT id, target_type, created_at
                FROM user_blocks WHERE blocker_id = ? ORDER BY created_at ASC, id ASC
                """, (row, rowNum) -> new BlockRow(
                uuid(row, "id"),
                row.getString("target_type"),
                instant(row, "created_at")
        ), userId);

        List<FollowingRow> authorFollowing = jdbc.query("""
                SELECT p.username, p.display_name
                FROM author_follows f
                JOIN owner_profiles p ON p.user_id = f.followee_id
                WHERE f.follower_id = ?
                ORDER BY f.created_at DESC, f.followee_id ASC
                """, (row, rowNum) -> new FollowingRow(
                row.getString("username"),
                row.getString("display_name")
        ), userId);

        NotificationPreferenceRow notificationPreferences = jdbc.query("""
                SELECT reminders_email, reminders_push, lost_pets_email, lost_pets_push,
                       moderation_email, moderation_push, community_email, community_push
                FROM notification_preferences WHERE user_id = ?
                """, (row, rowNum) -> new NotificationPreferenceRow(
                row.getBoolean("reminders_email"),
                row.getBoolean("reminders_push"),
                row.getBoolean("lost_pets_email"),
                row.getBoolean("lost_pets_push"),
                row.getBoolean("moderation_email"),
                row.getBoolean("moderation_push"),
                row.getBoolean("community_email"),
                row.getBoolean("community_push")
        ), userId).stream().findFirst().orElse(null);

        return new ExportData(
                account,
                dogs,
                attachments,
                healthEvents,
                medicalAlerts,
                galleryPhotos,
                reminders,
                completions,
                suggestions,
                reviews,
                placeComments,
                lostPets,
                lostPetReportPhotos,
                posts,
                communityPostPhotos,
                comments,
                communityCommentPhotos,
                placePhotos,
                reactions,
                appeals,
                reports,
                blocks,
                authorFollowing,
                notificationPreferences
        );
    }

    private static UUID uuid(ResultSet row, String column) throws SQLException {
        return row.getObject(column, UUID.class);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        java.sql.Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Double nullableDouble(ResultSet row, String column) throws SQLException {
        double value = row.getDouble(column);
        return row.wasNull() ? null : value;
    }

    private static Integer nullableInteger(ResultSet row, String column) throws SQLException {
        int value = row.getInt(column);
        return row.wasNull() ? null : value;
    }
}
