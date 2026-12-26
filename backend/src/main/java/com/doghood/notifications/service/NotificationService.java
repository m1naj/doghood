package com.doghood.notifications.service;

import com.doghood.blocks.service.BlockVisibilityService;
import com.doghood.common.moderation.ModerationRejectionReason;
import com.doghood.community.domain.CommunityComment;
import com.doghood.community.domain.CommunityPost;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.domain.City;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.identity.repo.CityRepository;
import com.doghood.lostpets.domain.LostPetReport;
import com.doghood.lostpets.domain.LostPetReportType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.notifications.domain.NotificationTopic;
import com.doghood.notifications.push.PushPayload;
import com.doghood.owner.repo.OwnerProfileRepository;
import com.doghood.pets.domain.Dog;
import com.doghood.reminders.domain.Reminder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Event-facing notification facade for moderation decisions, appeals, newly
 * published lost-pet reports and community posts. Recipient selection and
 * message text live here; delivery/preferences are handled by
 * {@link NotificationDeliveryService}. Text never includes passwords, tokens,
 * private notes or moderator-only data.
 */
@Service
public class NotificationService {

    private final NotificationDeliveryService delivery;
    private final AppUserRepository users;
    private final OwnerProfileRepository profiles;
    private final CityRepository cities;
    private final BlockVisibilityService blockVisibility;
    private final String frontendBaseUrl;
    private final long appealWindowDays;

    public NotificationService(
            NotificationDeliveryService delivery,
            AppUserRepository users,
            OwnerProfileRepository profiles,
            CityRepository cities,
            BlockVisibilityService blockVisibility,
            @Value("${doghood.notifications.frontend-base-url:http://localhost:3000}") String frontendBaseUrl,
            @Value("${doghood.moderation.appeal-window-days:14}") long appealWindowDays
    ) {
        String base = frontendBaseUrl == null ? "" : frontendBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        try {
            URI uri = URI.create(base);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((!scheme.equals("http") && !scheme.equals("https")) || uri.getHost() == null) {
                throw new IllegalArgumentException("invalid scheme");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "doghood.notifications.frontend-base-url must be a valid http(s) URL");
        }
        if (appealWindowDays < 1 || appealWindowDays > 90) {
            throw new IllegalArgumentException(
                    "doghood.moderation.appeal-window-days must be between 1 and 90");
        }
        this.delivery = delivery;
        this.users = users;
        this.profiles = profiles;
        this.cities = cities;
        this.blockVisibility = blockVisibility;
        this.frontendBaseUrl = base;
        this.appealWindowDays = appealWindowDays;
    }

    private static final DateTimeFormatter DUE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    public void notifyReminderDue(Reminder reminder, Dog dog, Collection<UUID> recipientIds) {
        if (recipientIds == null || recipientIds.isEmpty()) {
            return;
        }
        List<AppUser> recipients = new ArrayList<>();
        for (AppUser user : users.findAllById(new LinkedHashSet<>(recipientIds))) {
            if (!user.isDeleted() && user.isEnabled() && user.isEmailVerified()) {
                recipients.add(user);
            }
        }
        if (recipients.isEmpty()) {
            return;
        }
        String path = "/dog/" + dog.getId() + "/reminders";
        String timeZone = reminder.getTimeZone();
        String dueText;
        try {
            dueText = DUE_FORMAT.format(reminder.getDueAt().atZone(ZoneId.of(timeZone)));
        } catch (RuntimeException exception) {
            dueText = reminder.getDueAt().toString();
        }
        String subject = truncate("Напоминание Doghood: " + reminder.getTitle(), 200);
        String body = "Здравствуйте!\n\n"
                + "Напоминание для питомца " + dog.getName() + ": «" + reminder.getTitle() + "».\n"
                + "Срок: " + dueText + " (" + timeZone + ").\n\n"
                + "Открыть напоминания: " + absolute(path) + "\n"
                + "Настроить уведомления: " + absolute("/notifications") + "\n\n"
                + "Вы получили это письмо, потому что включили уведомления о напоминаниях в Doghood.";
        PushPayload push = new PushPayload(
                NotificationTopic.REMINDERS.name(),
                "Напоминание Doghood",
                truncate(reminder.getTitle() + " — " + dog.getName(), 200),
                path,
                "reminder-" + reminder.getId()
        );
        for (AppUser recipient : recipients) {
            delivery.deliverToUser(recipient, NotificationTopic.REMINDERS, subject, body, push);
        }
    }

    public void notifyModerationApproved(
            UUID authorId,
            ModerationTargetType type,
            UUID targetId,
            String linkPath
    ) {
        AppUser author = activeUser(authorId);
        if (author == null) {
            return;
        }
        String label = typeLabel(type);
        String path = normalizedLinkPath(linkPath, defaultPath(type));
        String subject = "Публикация одобрена — Doghood";
        String body = "Здравствуйте!\n\n"
                + "Ваша публикация (" + label + ") прошла модерацию и опубликована.\n"
                + "Открыть: " + absolute(path) + "\n"
                + preferencesFooter();
        PushPayload push = new PushPayload(
                NotificationTopic.MODERATION.name(),
                "Публикация одобрена",
                "Публикация одобрена: " + label + ".",
                path,
                "moderation-" + type.name().toLowerCase(Locale.ROOT) + "-" + targetId + "-approved"
        );
        delivery.deliverToUser(author, NotificationTopic.MODERATION, subject, body, push);
    }

    public void notifyModerationRejected(
            UUID authorId,
            ModerationTargetType type,
            UUID targetId,
            ModerationRejectionReason reason,
            String comment,
            String linkPath
    ) {
        AppUser author = activeUser(authorId);
        if (author == null) {
            return;
        }
        String label = typeLabel(type);
        String reasonLabel = rejectionReasonLabel(reason);
        String path = normalizedLinkPath(linkPath, defaultPath(type));
        String normalizedComment = trimToNull(comment);
        String subject = "Публикация отклонена — Doghood";
        StringBuilder body = new StringBuilder();
        body.append("Здравствуйте!\n\n")
                .append("Ваша публикация (").append(label).append(") отклонена модератором.\n")
                .append("Причина: ").append(reasonLabel).append(".\n");
        if (normalizedComment != null) {
            body.append("Комментарий модератора: ").append(excerpt(normalizedComment, 500)).append("\n");
        }
        body.append("Вы можете подать апелляцию в течение ").append(appealWindowDays).append(" дн. ")
                .append("в разделе публикации: ").append(absolute(path)).append("\n")
                .append(preferencesFooter());
        PushPayload push = new PushPayload(
                NotificationTopic.MODERATION.name(),
                "Публикация отклонена",
                "Публикация отклонена: " + label + " (" + reasonLabel + ").",
                path,
                "moderation-" + type.name().toLowerCase(Locale.ROOT) + "-" + targetId + "-rejected"
        );
        delivery.deliverToUser(author, NotificationTopic.MODERATION, subject, body.toString(), push);
    }

    public void notifyAppealDecided(
            UUID appellantId,
            ModerationTargetType type,
            UUID targetId,
            boolean overturned,
            String note,
            String linkPath
    ) {
        AppUser author = activeUser(appellantId);
        if (author == null) {
            return;
        }
        String label = typeLabel(type);
        String path = normalizedLinkPath(linkPath, defaultPath(type));
        String normalizedNote = trimToNull(note);
        String outcome = overturned
                ? "Апелляция удовлетворена. Публикация (" + label + ") опубликована."
                : "Апелляция отклонена. Решение модерации оставлено в силе.";
        String subject = "Решение по апелляции — Doghood";
        StringBuilder body = new StringBuilder();
        body.append("Здравствуйте!\n\n")
                .append(outcome).append("\n");
        if (normalizedNote != null) {
            body.append("Комментарий: ").append(excerpt(normalizedNote, 500)).append("\n");
        }
        body.append("Открыть: ").append(absolute(path)).append("\n")
                .append(preferencesFooter());
        PushPayload push = new PushPayload(
                NotificationTopic.MODERATION.name(),
                overturned ? "Апелляция удовлетворена" : "Апелляция отклонена",
                overturned ? "Публикация опубликована после апелляции." : "Решение модерации оставлено в силе.",
                path,
                "appeal-" + targetId + (overturned ? "-overturned" : "-upheld")
        );
        delivery.deliverToUser(author, NotificationTopic.MODERATION, subject, body.toString(), push);
    }

    public void notifyLostPetPublished(LostPetReport report) {
        City city = cities.findById(report.getCityId()).orElse(null);
        if (city == null) {
            return;
        }
        Set<UUID> hiddenByBlock = blockVisibility.hiddenAuthorIds(report.getAuthorId());
        List<AppUser> recipients = cityResidents(city.getId(), report.getAuthorId(), hiddenByBlock);
        if (recipients.isEmpty()) {
            return;
        }
        boolean lost = report.getReportType() == LostPetReportType.LOST;
        String kind = lost ? "Потерялся питомец" : "Найдена собака";
        String petName = trimToNull(report.getPetName());
        String path = "/lost-pets";
        String subject = truncate(kind + " — " + city.getName(), 200);
        String pushTitle = truncate(petName == null ? kind : kind + ": " + petName, 120);
        String pushBody = truncate(
                joinNonBlank(
                        report.getApproximateArea(),
                        excerpt(report.getDescription(), 120)
                ),
                240
        );
        String body = "Здравствуйте!\n\n"
                + "В вашем городе (" + city.getName() + ") новое объявление: "
                + kind.toLowerCase(Locale.ROOT)
                + (petName == null ? "" : " (кличка: " + petName + ")") + ".\n"
                + "Район: " + report.getApproximateArea() + "\n"
                + "Описание: " + excerpt(report.getDescription(), 300) + "\n\n"
                + "Открыть ленту: " + absolute(path) + "\n"
                + "Настроить уведомления: " + absolute("/notifications") + "\n\n"
                + "Вы получили это письмо, потому что включили уведомления о потеряшках в Doghood.";
        PushPayload push = new PushPayload(
                NotificationTopic.LOST_PETS.name(),
                pushTitle,
                pushBody,
                path,
                "lost-pet-" + report.getId()
        );
        for (AppUser recipient : recipients) {
            delivery.deliverToUser(recipient, NotificationTopic.LOST_PETS, subject, body, push);
        }
    }

    public void notifyCommunityPostPublished(CommunityPost post) {
        City city = cities.findById(post.getCityId()).orElse(null);
        if (city == null) {
            return;
        }
        Set<UUID> hiddenByBlock = blockVisibility.hiddenAuthorIds(post.getAuthorId());
        List<AppUser> recipients = cityResidents(city.getId(), post.getAuthorId(), hiddenByBlock);
        if (recipients.isEmpty()) {
            return;
        }
        String path = "/community";
        String preview = excerpt(post.getBody(), 240);
        String subject = truncate("Новое в сообществе — " + city.getName(), 200);
        String body = "Здравствуйте!\n\n"
                + "В городском сообществе (" + city.getName() + ") новый пост:\n\n"
                + preview + "\n\n"
                + "Открыть: " + absolute(path) + "\n"
                + "Настроить уведомления: " + absolute("/notifications") + "\n\n"
                + "Вы получили это письмо, потому что включили уведомления о жизни сообщества в Doghood.";
        PushPayload push = new PushPayload(
                NotificationTopic.COMMUNITY.name(),
                truncate("Новое в сообществе " + city.getName(), 120),
                excerpt(post.getBody(), 160),
                path,
                "community-" + post.getId()
        );
        for (AppUser recipient : recipients) {
            delivery.deliverToUser(recipient, NotificationTopic.COMMUNITY, subject, body, push);
        }
    }

    /**
     * Notifies the post author about a published comment (trusted immediate
     * publication, moderation approval or successful appeal). Commenters never
     * learn each other's identity and blocked pairs are skipped in both
     * directions; own comments on own posts produce no notification.
     */
    public void notifyCommunityCommentPublished(CommunityComment comment, CommunityPost post) {
        if (comment == null || post == null) {
            return;
        }
        if (post.getAuthorId().equals(comment.getAuthorId())) {
            return;
        }
        if (blockVisibility.hiddenAuthorIds(post.getAuthorId()).contains(comment.getAuthorId())) {
            return;
        }
        AppUser recipient = activeUser(post.getAuthorId());
        if (recipient == null) {
            return;
        }
        String path = "/community";
        String preview = excerpt(comment.getBody(), 300);
        String subject = "Новый комментарий к вашей публикации — Doghood";
        String body = "Здравствуйте!\n\n"
                + "К вашей публикации в сообществе добавлен новый комментарий:\n\n"
                + preview + "\n\n"
                + "Открыть: " + absolute(path) + "\n"
                + "Настроить уведомления: " + absolute("/notifications") + "\n\n"
                + "Вы получили это письмо, потому что включили уведомления о жизни сообщества в Doghood.";
        PushPayload push = new PushPayload(
                NotificationTopic.COMMUNITY.name(),
                "Новый комментарий к вашей публикации",
                excerpt(comment.getBody(), 160),
                path,
                "community-comment-" + comment.getId()
        );
        delivery.deliverToUser(recipient, NotificationTopic.COMMUNITY, subject, body, push);
    }

    private AppUser activeUser(UUID userId) {
        if (userId == null) {
            return null;
        }
        return users.findById(userId)
                .filter(user -> !user.isDeleted() && user.isEnabled() && user.isEmailVerified())
                .orElse(null);
    }

    private List<AppUser> cityResidents(UUID cityId, UUID excludeUserId, Set<UUID> excludedUserIds) {
        List<UUID> ids = profiles.findOnboardedUserIdsByCityId(cityId);
        if (ids.isEmpty()) {
            return List.of();
        }
        Set<UUID> wanted = new LinkedHashSet<>(ids);
        List<AppUser> result = new ArrayList<>();
        for (AppUser user : users.findAllById(wanted)) {
            if (excludeUserId != null && excludeUserId.equals(user.getId())) {
                continue;
            }
            if (excludedUserIds != null && excludedUserIds.contains(user.getId())) {
                continue;
            }
            if (!user.isDeleted() && user.isEnabled() && user.isEmailVerified()) {
                result.add(user);
            }
        }
        return result;
    }

    private String absolute(String path) {
        return frontendBaseUrl + path;
    }

    private String preferencesFooter() {
        return "Настроить уведомления: " + absolute("/notifications") + "\n\n"
                + "Вы получили это письмо, потому что тема уведомлений включена в настройках Doghood.";
    }

    private static String normalizedLinkPath(String raw, String fallback) {
        if (raw == null) {
            return fallback;
        }
        String candidate = raw.trim();
        if (!candidate.startsWith("/") || candidate.startsWith("//") || candidate.length() > 300) {
            return fallback;
        }
        for (int i = 0; i < candidate.length(); i++) {
            char ch = candidate.charAt(i);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch) || ch == '\\') {
                return fallback;
            }
        }
        return candidate;
    }

    private static String defaultPath(ModerationTargetType type) {
        return switch (type) {
            case PLACE_SUGGESTION -> "/places/suggest";
            case PLACE_REVIEW, PLACE_COMMENT, PLACE_PHOTO -> "/map";
            case LOST_PET_REPORT -> "/lost-pets";
            case COMMUNITY_POST, COMMUNITY_COMMENT -> "/community";
            case USER, CONTENT_REPORT, QUARANTINE_FILE -> "/notifications";
        };
    }

    private static String typeLabel(ModerationTargetType type) {
        return switch (type) {
            case PLACE_SUGGESTION -> "предложенное место";
            case PLACE_REVIEW -> "отзыв о месте";
            case PLACE_COMMENT -> "комментарий к месту";
            case PLACE_PHOTO -> "фото места";
            case LOST_PET_REPORT -> "объявление о потеряшке";
            case COMMUNITY_POST -> "публикация в сообществе";
            case COMMUNITY_COMMENT -> "комментарий к публикации";
            case USER, CONTENT_REPORT, QUARANTINE_FILE -> "материал";
        };
    }

    private static String rejectionReasonLabel(ModerationRejectionReason reason) {
        if (reason == null) {
            return "причина не указана";
        }
        return switch (reason) {
            case SPAM -> "спам или реклама";
            case OFF_TOPIC -> "не по теме";
            case INACCURATE -> "недостоверная информация";
            case PERSONAL_DATA -> "персональные данные";
            case OFFENSIVE -> "оскорбительное содержание";
            case DUPLICATE -> "дубликат";
            case OTHER -> "другая причина";
        };
    }

    private static String joinNonBlank(String first, String second) {
        String a = trimToNull(first);
        String b = trimToNull(second);
        if (a == null) {
            return b == null ? "" : b;
        }
        if (b == null) {
            return a;
        }
        return a + " · " + b;
    }

    private static String excerpt(String raw, int maxLength) {
        if (raw == null) {
            return "";
        }
        String collapsed = raw.trim().replaceAll("\\s+", " ");
        if (collapsed.length() <= maxLength) {
            return collapsed;
        }
        int cut = Math.max(1, maxLength - 1);
        return collapsed.substring(0, cut).stripTrailing() + "…";
    }

    private static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
