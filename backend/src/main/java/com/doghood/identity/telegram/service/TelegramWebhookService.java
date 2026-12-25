package com.doghood.identity.telegram.service;

import com.doghood.common.api.RateLimitedException;
import com.doghood.identity.telegram.TelegramBotClient;
import com.doghood.identity.telegram.exception.TelegramUnavailableException;
import com.doghood.identity.telegram.exception.TelegramWebhookForbiddenException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

/**
 * Parses Telegram Bot API webhook updates: /start <token> binds the Telegram
 * user to a pending deep link and asks to share the contact; a shared contact
 * whose user_id equals the sender completes phone verification. Replies are
 * best-effort and never contain tokens, phone numbers or Telegram data in logs.
 */
@Service
public class TelegramWebhookService {

    public static final String REPLY_START_HELP =
            "Откройте Doghood → «Профиль» → «Подтвердить через Telegram» и нажмите кнопку ещё раз.";
    public static final String REPLY_LINK_INVALID =
            "Ссылка недействительна или истекла. Запросите новую в Doghood.";
    public static final String REPLY_LINK_OTHER_USER =
            "Эта ссылка уже привязана к другому Telegram-аккаунту. Запросите новую в Doghood.";
    public static final String REPLY_SHARE_REQUEST =
            "Чтобы подтвердить номер для Doghood, нажмите кнопку «Поделиться номером» ниже.";
    public static final String REPLY_CONTACT_WRONG =
            "Поделитесь, пожалуйста, своим номером кнопкой «Поделиться номером».";
    public static final String REPLY_NO_ACTIVE_LINK =
            "Активная ссылка не найдена. Откройте Doghood → «Профиль» → «Подтвердить через Telegram».";
    public static final String REPLY_PHONE_USED =
            "Этот номер уже подтверждён другим аккаунтом Doghood. Войдите в тот аккаунт или используйте другой номер.";
    public static final String REPLY_PHONE_INVALID =
            "Не удалось распознать номер телефона. Запросите новую ссылку в Doghood.";
    public static final String REPLY_RATE_LIMITED =
            "Слишком много попыток подтверждения номера. Попробуйте позже.";
    public static final String REPLY_VERIFIED =
            "Номер подтверждён для Doghood. Вернитесь в профиль Doghood — телефон уже отмечен как подтверждённый.";

    private final TelegramPhoneService phones;
    private final TelegramBotClient bot;

    public TelegramWebhookService(TelegramPhoneService phones, TelegramBotClient bot) {
        this.phones = phones;
        this.bot = bot;
    }

    public void handle(String suppliedSecret, JsonNode update) {
        if (!secretMatches(suppliedSecret, phones.webhookSecret())) {
            throw new TelegramWebhookForbiddenException();
        }
        if (!phones.isEnabled()) {
            throw new TelegramUnavailableException();
        }
        if (update == null || !update.isObject()) {
            return;
        }
        JsonNode message = update.get("message");
        if (message == null || !message.isObject()) {
            return;
        }
        JsonNode from = message.get("from");
        JsonNode chat = message.get("chat");
        if (from == null || chat == null || !from.isObject() || !chat.isObject()) {
            return;
        }
        if (from.path("is_bot").asBoolean(false)) {
            return;
        }
        Long fromId = longValue(from.get("id"));
        Long chatId = longValue(chat.get("id"));
        if (fromId == null || chatId == null) {
            return;
        }
        JsonNode textNode = message.get("text");
        if (textNode != null && textNode.isString()) {
            String text = textNode.asText("").trim();
            List<String> parts = Arrays.asList(text.split("\\s+"));
            if (!parts.isEmpty() && parts.get(0).startsWith("/start")) {
                String payload = parts.size() > 1 ? parts.get(1) : "";
                handleStart(chatId, fromId, payload);
            }
            return;
        }
        JsonNode contact = message.get("contact");
        if (contact != null && contact.isObject()) {
            Long contactUserId = longValue(contact.get("user_id"));
            JsonNode phoneNode = contact.get("phone_number");
            String rawPhone = phoneNode != null && phoneNode.isString()
                    ? phoneNode.asText("")
                    : null;
            handleContact(chatId, fromId, contactUserId, rawPhone);
        }
    }

    private void handleStart(long chatId, long fromId, String payload) {
        if (payload == null || payload.isBlank()) {
            reply(chatId, REPLY_START_HELP, TelegramBotClient.Keyboard.NONE);
            return;
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        TelegramPhoneService.BindOutcome outcome = phones.bindStart(payload, fromId, chatId, now);
        switch (outcome) {
            case BOUND -> reply(chatId, REPLY_SHARE_REQUEST, TelegramBotClient.Keyboard.SHARE_CONTACT);
            case OTHER_USER -> reply(chatId, REPLY_LINK_OTHER_USER, TelegramBotClient.Keyboard.NONE);
            case INVALID -> reply(chatId, REPLY_LINK_INVALID, TelegramBotClient.Keyboard.NONE);
        }
    }

    private void handleContact(long chatId, long fromId, Long contactUserId, String rawPhone) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        try {
            TelegramPhoneService.ContactOutcome outcome =
                    phones.verifyContact(fromId, contactUserId, rawPhone, now);
            switch (outcome) {
                case VERIFIED -> reply(chatId, REPLY_VERIFIED, TelegramBotClient.Keyboard.REMOVE);
                case ALREADY_USED -> reply(chatId, REPLY_PHONE_USED, TelegramBotClient.Keyboard.REMOVE);
                case INVALID_PHONE -> reply(chatId, REPLY_PHONE_INVALID, TelegramBotClient.Keyboard.NONE);
                case INVALID_CONTACT -> reply(chatId, REPLY_CONTACT_WRONG, TelegramBotClient.Keyboard.SHARE_CONTACT);
                case NO_ACTIVE_LINK, LINK_EXPIRED -> reply(chatId, REPLY_NO_ACTIVE_LINK, TelegramBotClient.Keyboard.NONE);
                case ACCOUNT_UNAVAILABLE -> reply(chatId, REPLY_NO_ACTIVE_LINK, TelegramBotClient.Keyboard.NONE);
            }
        } catch (RateLimitedException exception) {
            reply(chatId, REPLY_RATE_LIMITED, TelegramBotClient.Keyboard.NONE);
        }
    }

    private void reply(long chatId, String text, TelegramBotClient.Keyboard keyboard) {
        try {
            bot.sendMessage(chatId, text, keyboard);
        } catch (RuntimeException exception) {
            // Best-effort: verification state is already committed; never log reply content.
        }
    }

    private static boolean secretMatches(String supplied, String expected) {
        if (supplied == null || expected == null || expected.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                supplied.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static Long longValue(JsonNode node) {
        if (node == null || !node.isIntegralNumber()) {
            return null;
        }
        try {
            return node.asLong();
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
