package com.doghood.account.service;

import com.doghood.account.api.dto.AccountExportResponse;
import com.doghood.account.api.dto.AccountExportResponse.AccountInfo;
import com.doghood.account.api.dto.AccountExportResponse.AppealExport;
import com.doghood.account.api.dto.AccountExportResponse.AttachmentExport;
import com.doghood.account.api.dto.AccountExportResponse.BlockedAuthorExport;
import com.doghood.account.api.dto.AccountExportResponse.ChannelPreference;
import com.doghood.account.api.dto.AccountExportResponse.CityInfo;
import com.doghood.account.api.dto.AccountExportResponse.CommunityCommentExport;
import com.doghood.account.api.dto.AccountExportResponse.CommunityCommentPhotoExport;
import com.doghood.account.api.dto.AccountExportResponse.CommunityReactionExport;
import com.doghood.account.api.dto.AccountExportResponse.PlacePhotoExport;
import com.doghood.account.api.dto.AccountExportResponse.CommunityPostExport;
import com.doghood.account.api.dto.AccountExportResponse.CommunityPostPhotoExport;
import com.doghood.account.api.dto.AccountExportResponse.DogExport;
import com.doghood.account.api.dto.AccountExportResponse.FollowingExport;
import com.doghood.account.api.dto.AccountExportResponse.HealthEventExport;
import com.doghood.account.api.dto.AccountExportResponse.LostPetReportExport;
import com.doghood.account.api.dto.AccountExportResponse.LostPetReportPhotoExport;
import com.doghood.account.api.dto.AccountExportResponse.NotificationPreferencesExport;
import com.doghood.account.api.dto.AccountExportResponse.PlaceCommentExport;
import com.doghood.account.api.dto.AccountExportResponse.PlaceReviewExport;
import com.doghood.account.api.dto.AccountExportResponse.PlaceSuggestionExport;
import com.doghood.account.api.dto.AccountExportResponse.ProfileAvatarExport;
import com.doghood.account.api.dto.AccountExportResponse.ReminderCompletionExport;
import com.doghood.account.api.dto.AccountExportResponse.ReminderExport;
import com.doghood.account.api.dto.AccountExportResponse.SubmittedReportExport;
import com.doghood.account.repo.AccountExportRepository;
import com.doghood.account.repo.AccountExportRepository.AccountRow;
import com.doghood.account.repo.AccountExportRepository.AppealRow;
import com.doghood.account.repo.AccountExportRepository.AttachmentRow;
import com.doghood.account.repo.AccountExportRepository.BlockRow;
import com.doghood.account.repo.AccountExportRepository.CityRow;
import com.doghood.account.repo.AccountExportRepository.CommentRow;
import com.doghood.account.repo.AccountExportRepository.CommunityCommentPhotoRow;
import com.doghood.account.repo.AccountExportRepository.CommunityPostPhotoRow;
import com.doghood.account.repo.AccountExportRepository.CompletionRow;
import com.doghood.account.repo.AccountExportRepository.DogRow;
import com.doghood.account.repo.AccountExportRepository.FollowingRow;
import com.doghood.account.repo.AccountExportRepository.HealthEventRow;
import com.doghood.account.repo.AccountExportRepository.LostPetReportPhotoRow;
import com.doghood.account.repo.AccountExportRepository.LostPetRow;
import com.doghood.account.repo.AccountExportRepository.NotificationPreferenceRow;
import com.doghood.account.repo.AccountExportRepository.PlaceCommentRow;
import com.doghood.account.repo.AccountExportRepository.PlacePhotoRow;
import com.doghood.account.repo.AccountExportRepository.PostRow;
import com.doghood.account.repo.AccountExportRepository.ReactionRow;
import com.doghood.account.repo.AccountExportRepository.ReminderRow;
import com.doghood.account.repo.AccountExportRepository.ReportRow;
import com.doghood.account.repo.AccountExportRepository.ReviewRow;
import com.doghood.account.repo.AccountExportRepository.SuggestionRow;
import com.doghood.attachments.storage.S3StorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AccountExportService {

    private static final Duration MIN_LINK_TTL = Duration.ofMinutes(5);
    private static final Duration MAX_LINK_TTL = Duration.ofHours(24);

    private final AccountExportRepository repository;
    private final S3StorageService storage;
    private final Duration fileLinkTtl;

    public AccountExportService(
            AccountExportRepository repository,
            S3StorageService storage,
            @Value("${doghood.account.export-file-link-ttl:PT1H}") Duration fileLinkTtl
    ) {
        if (fileLinkTtl == null || fileLinkTtl.compareTo(MIN_LINK_TTL) < 0
                || fileLinkTtl.compareTo(MAX_LINK_TTL) > 0) {
            throw new IllegalArgumentException(
                    "doghood.account.export-file-link-ttl must be between 5 minutes and 24 hours");
        }
        this.repository = repository;
        this.storage = storage;
        this.fileLinkTtl = fileLinkTtl;
    }

    @Transactional(readOnly = true)
    public AccountExportResponse export(UUID userId) {
        AccountExportRepository.ExportData data = repository.load(userId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        List<AttachmentExport> attachments = new ArrayList<>(data.attachments().size());
        for (AttachmentRow row : data.attachments()) {
            S3StorageService.PresignedDownload download = storage.presignGet(row.storageKey(), fileLinkTtl);
            attachments.add(new AttachmentExport(
                    row.id(),
                    row.dogId(),
                    row.purpose(),
                    row.mimeType(),
                    row.sizeBytes(),
                    row.metadataStripped(),
                    row.createdAt(),
                    row.antivirusCheckedAt(),
                    download.url(),
                    download.expiresAt()
            ));
        }

        List<CommunityPostPhotoExport> communityPostPhotos =
                new ArrayList<>(data.communityPostPhotos().size());
        for (CommunityPostPhotoRow row : data.communityPostPhotos()) {
            S3StorageService.PresignedDownload download = storage.presignGet(row.storageKey(), fileLinkTtl);
            communityPostPhotos.add(new CommunityPostPhotoExport(
                    row.postId(),
                    row.mimeType(),
                    row.sizeBytes(),
                    row.metadataStripped(),
                    row.createdAt(),
                    row.antivirusCheckedAt(),
                    download.url(),
                    download.expiresAt()
            ));
        }

        List<CommunityCommentPhotoExport> communityCommentPhotos =
                new ArrayList<>(data.communityCommentPhotos().size());
        for (CommunityCommentPhotoRow row : data.communityCommentPhotos()) {
            S3StorageService.PresignedDownload download = storage.presignGet(row.storageKey(), fileLinkTtl);
            communityCommentPhotos.add(new CommunityCommentPhotoExport(
                    row.commentId(),
                    row.mimeType(),
                    row.sizeBytes(),
                    row.metadataStripped(),
                    row.createdAt(),
                    row.antivirusCheckedAt(),
                    download.url(),
                    download.expiresAt()
            ));
        }

        List<PlacePhotoExport> placePhotos = new ArrayList<>(data.placePhotos().size());
        for (PlacePhotoRow row : data.placePhotos()) {
            S3StorageService.PresignedDownload download = storage.presignGet(row.storageKey(), fileLinkTtl);
            placePhotos.add(new PlacePhotoExport(
                    row.placeId(),
                    row.mimeType(),
                    row.sizeBytes(),
                    row.moderationStatus(),
                    row.metadataStripped(),
                    row.createdAt(),
                    row.antivirusCheckedAt(),
                    download.url(),
                    download.expiresAt()
            ));
        }

        List<LostPetReportPhotoExport> lostPetPhotos = new ArrayList<>(data.lostPetReportPhotos().size());
        for (LostPetReportPhotoRow row : data.lostPetReportPhotos()) {
            S3StorageService.PresignedDownload download = storage.presignGet(row.storageKey(), fileLinkTtl);
            lostPetPhotos.add(new LostPetReportPhotoExport(
                    row.reportId(),
                    row.mimeType(),
                    row.sizeBytes(),
                    row.metadataStripped(),
                    row.createdAt(),
                    row.antivirusCheckedAt(),
                    download.url(),
                    download.expiresAt()
            ));
        }

        Map<UUID, List<ReminderCompletionExport>> completionsByReminder = new HashMap<>();
        for (CompletionRow completion : data.completions()) {
            completionsByReminder.computeIfAbsent(completion.reminderId(), key -> new ArrayList<>())
                    .add(new ReminderCompletionExport(
                            completion.dueAt(),
                            completion.completedAt(),
                            completion.nextDueAt()
                    ));
        }

        ProfileAvatarExport avatar = toProfileAvatar(data.account());
        List<FollowingExport> following = data.authorFollowing().stream()
                .map(this::toFollowing)
                .toList();

        return new AccountExportResponse(
                1,
                now,
                "Attachment download links expire at downloadUrlExpiresAt. Passwords, sessions, "
                        + "other users' personal data and quarantined/rejected uploads are not included.",
                toAccountInfo(data.account(), avatar),
                data.dogs().stream().map(this::toDog).toList(),
                attachments,
                data.healthEvents().stream().map(this::toHealthEvent).toList(),
                data.medicalAlerts().stream().map(this::toMedicalAlert).toList(),
                data.galleryPhotos().stream().map(this::toGalleryPhoto).toList(),
                data.reminders().stream()
                        .map(row -> toReminder(row, completionsByReminder.getOrDefault(row.id(), List.of())))
                        .toList(),
                data.suggestions().stream().map(this::toSuggestion).toList(),
                data.reviews().stream().map(this::toReview).toList(),
                data.placeComments().stream().map(this::toPlaceComment).toList(),
                data.lostPets().stream().map(this::toLostPet).toList(),
                lostPetPhotos,
                data.posts().stream().map(this::toPost).toList(),
                communityPostPhotos,
                data.comments().stream().map(this::toComment).toList(),
                communityCommentPhotos,
                placePhotos,
                data.reactions().stream().map(this::toReaction).toList(),
                data.appeals().stream().map(this::toAppeal).toList(),
                data.reports().stream().map(this::toReport).toList(),
                data.blocks().stream().map(this::toBlock).toList(),
                following,
                toNotificationPreferences(data.notificationPreferences())
        );
    }

    private ProfileAvatarExport toProfileAvatar(AccountRow row) {
        if (row.avatarStorageKey() == null) {
            return null;
        }
        S3StorageService.PresignedDownload download =
                storage.presignGet(row.avatarStorageKey(), fileLinkTtl);
        return new ProfileAvatarExport(
                row.avatarMimeType(),
                row.avatarSizeBytes() == null ? 0L : row.avatarSizeBytes(),
                Boolean.TRUE.equals(row.avatarMetadataStripped()),
                row.avatarCreatedAt(),
                row.avatarAntivirusCheckedAt(),
                download.url(),
                download.expiresAt()
        );
    }

    private FollowingExport toFollowing(FollowingRow row) {
        return new FollowingExport(row.username(), row.displayName());
    }

    private static NotificationPreferencesExport toNotificationPreferences(NotificationPreferenceRow row) {
        if (row == null) {
            return new NotificationPreferencesExport(
                    new ChannelPreference(true, true),
                    new ChannelPreference(true, true),
                    new ChannelPreference(true, true),
                    new ChannelPreference(false, false)
            );
        }
        return new NotificationPreferencesExport(
                new ChannelPreference(row.remindersEmail(), row.remindersPush()),
                new ChannelPreference(row.lostPetsEmail(), row.lostPetsPush()),
                new ChannelPreference(row.moderationEmail(), row.moderationPush()),
                new ChannelPreference(row.communityEmail(), row.communityPush())
        );
    }

    private static AccountInfo toAccountInfo(AccountRow row, ProfileAvatarExport avatar) {
        CityRow city = row.city();
        CityInfo cityInfo = city == null ? null : new CityInfo(
                city.id(),
                city.name(),
                city.region(),
                city.countryCode(),
                city.timeZone(),
                city.demo(),
                city.centerLat(),
                city.centerLon()
        );
        boolean roleTrusted = "MODERATOR".equals(row.role()) || "ADMIN".equals(row.role());
        return new AccountInfo(
                row.id(),
                row.email(),
                row.username(),
                row.displayName(),
                row.bio(),
                avatar,
                row.role(),
                row.emailVerified(),
                row.createdAt(),
                row.onboardingCompleted(),
                row.locale(),
                cityInfo,
                row.phoneE164(),
                row.phoneVerified(),
                roleTrusted || row.trustedPublisher(),
                roleTrusted ? "ROLE" : row.trustedSource(),
                roleTrusted ? null : row.trustedAt()
        );
    }

    private DogExport toDog(DogRow row) {
        return new DogExport(
                row.id(),
                row.name(),
                row.breed(),
                row.birthDate(),
                row.sex(),
                row.notes(),
                row.publicProfile(),
                row.photoAttachmentId(),
                row.createdAt(),
                row.updatedAt()
        );
    }

    private HealthEventExport toHealthEvent(HealthEventRow row) {
        BigDecimal weightKg = null;
        if (row.weightGrams() != null) {
            weightKg = BigDecimal.valueOf(row.weightGrams(), 3).stripTrailingZeros();
            if (weightKg.scale() < 0) {
                weightKg = weightKg.setScale(0);
            }
        }
        return new HealthEventExport(
                row.id(),
                row.dogId(),
                row.type(),
                row.eventDate(),
                row.notes(),
                weightKg,
                row.clinicName(),
                row.vetName(),
                row.visitReason(),
                row.recommendations(),
                row.costRub(),
                row.vaccineName(),
                row.nextDueDate(),
                row.attachmentId(),
                row.createdAt()
        );
    }

    private com.doghood.account.api.dto.AccountExportResponse.MedicalAlertExport toMedicalAlert(
            com.doghood.account.repo.AccountExportRepository.MedicalAlertRow row
    ) {
        return new com.doghood.account.api.dto.AccountExportResponse.MedicalAlertExport(
                row.id(),
                row.dogId(),
                row.kind(),
                row.title(),
                row.details(),
                row.severity(),
                row.createdAt()
        );
    }

    private com.doghood.account.api.dto.AccountExportResponse.GalleryPhotoExport toGalleryPhoto(
            com.doghood.account.repo.AccountExportRepository.GalleryPhotoRow row
    ) {
        return new com.doghood.account.api.dto.AccountExportResponse.GalleryPhotoExport(
                row.id(),
                row.dogId(),
                row.attachmentId(),
                row.caption(),
                row.capturedOn(),
                row.createdAt()
        );
    }

    private ReminderExport toReminder(ReminderRow row, List<ReminderCompletionExport> history) {
        return new ReminderExport(
                row.id(),
                row.dogId(),
                row.title(),
                row.dueAt(),
                row.timeZone(),
                row.recurrence(),
                row.status(),
                row.createdAt(),
                row.updatedAt(),
                history
        );
    }

    private PlaceSuggestionExport toSuggestion(SuggestionRow row) {
        return new PlaceSuggestionExport(
                row.id(),
                row.placeId(),
                row.status(),
                row.name(),
                row.categorySlug(),
                row.categoryName(),
                row.address(),
                row.lat(),
                row.lon(),
                row.createdAt(),
                row.updatedAt(),
                row.moderatedAt(),
                row.rejectionReason(),
                row.rejectionComment()
        );
    }

    private PlaceReviewExport toReview(ReviewRow row) {
        return new PlaceReviewExport(
                row.id(),
                row.placeId(),
                row.placeName(),
                row.rating(),
                row.text(),
                row.moderationStatus(),
                row.createdAt(),
                row.updatedAt(),
                row.rejectionReason(),
                row.rejectionComment()
        );
    }

    private PlaceCommentExport toPlaceComment(PlaceCommentRow row) {
        return new PlaceCommentExport(
                row.id(),
                row.placeId(),
                row.placeName(),
                row.body(),
                row.moderationStatus(),
                row.createdAt(),
                row.updatedAt(),
                row.publishedAt(),
                row.moderatedAt(),
                row.rejectionReason(),
                row.rejectionComment(),
                row.autoPublished()
        );
    }

    private LostPetReportExport toLostPet(LostPetRow row) {
        return new LostPetReportExport(
                row.id(),
                row.dogId(),
                row.reportType(),
                row.status(),
                row.petName(),
                row.description(),
                row.approximateArea(),
                row.approxLat(),
                row.approxLon(),
                row.eventAt(),
                row.contact(),
                row.cityId(),
                row.cityName(),
                row.createdAt(),
                row.updatedAt(),
                row.publishedAt(),
                row.expiresAt(),
                row.closedAt(),
                row.extendedAt(),
                row.moderatedAt(),
                row.rejectionReason(),
                row.rejectionComment()
        );
    }

    private CommunityPostExport toPost(PostRow row) {
        return new CommunityPostExport(
                row.id(),
                row.body(),
                row.cityId(),
                row.cityName(),
                row.status(),
                row.createdAt(),
                row.updatedAt(),
                row.publishedAt(),
                row.moderatedAt(),
                row.rejectionReason(),
                row.rejectionComment()
        );
    }

    private CommunityCommentExport toComment(CommentRow row) {
        return new CommunityCommentExport(
                row.id(),
                row.postId(),
                row.body(),
                row.status(),
                row.createdAt(),
                row.updatedAt(),
                row.publishedAt(),
                row.moderatedAt(),
                row.rejectionReason(),
                row.rejectionComment(),
                row.autoPublished()
        );
    }

    private CommunityReactionExport toReaction(ReactionRow row) {
        return new CommunityReactionExport(
                row.id(),
                row.targetType(),
                row.targetId(),
                row.reaction(),
                row.createdAt(),
                row.updatedAt()
        );
    }

    private AppealExport toAppeal(AppealRow row) {
        return new AppealExport(
                row.id(),
                row.targetType(),
                row.targetId(),
                row.status(),
                row.text(),
                row.createdAt(),
                row.decidedAt(),
                row.decisionNote()
        );
    }

    private SubmittedReportExport toReport(ReportRow row) {
        return new SubmittedReportExport(
                row.id(),
                row.targetType(),
                row.targetId(),
                row.reason(),
                row.comment(),
                row.status(),
                row.createdAt(),
                row.resolvedAt(),
                row.resolutionNote()
        );
    }

    private BlockedAuthorExport toBlock(BlockRow row) {
        return new BlockedAuthorExport(row.id(), row.targetType(), row.createdAt());
    }
}
