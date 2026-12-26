package com.doghood.identity.telegram;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal Telegram Bot API sendMessage adapter using JDK HttpClient. Used for
 * replies after /start and contact sharing; the bot token is part of the URL
 * and is never logged. Without a configured token sending is a no-op.
 */
@Component
public class TelegramBotApiClient implements TelegramBotClient {

    private final String botToken;
    private final String apiBaseUrl;
    private final Duration sendTimeout;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public TelegramBotApiClient(
            @Value("${doghood.telegram.bot-token:}") String botToken,
            @Value("${doghood.telegram.api-base-url:https://api.telegram.org}") String apiBaseUrl,
            @Value("${doghood.telegram.send-timeout:PT5S}") Duration sendTimeout,
            ObjectMapper objectMapper
    ) {
        this.botToken = botToken == null ? "" : botToken.trim();
        String base = apiBaseUrl == null ? "" : apiBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        URI uri;
        try {
            uri = URI.create(base);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("doghood.telegram.api-base-url must be a valid http(s) URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if ((!scheme.equals("http") && !scheme.equals("https")) || uri.getHost() == null) {
            throw new IllegalArgumentException("doghood.telegram.api-base-url must be a valid http(s) URL");
        }
        if (sendTimeout == null
                || sendTimeout.compareTo(Duration.ofSeconds(1)) < 0
                || sendTimeout.compareTo(Duration.ofSeconds(60)) > 0) {
            throw new IllegalArgumentException("doghood.telegram.send-timeout must be between 1 and 60 seconds");
        }
        this.apiBaseUrl = base;
        this.sendTimeout = sendTimeout;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(sendTimeout)
                .build();
    }

    @Override
    public void sendMessage(long chatId, String text, Keyboard keyboard) {
        if (botToken.isEmpty() || text == null) {
            return;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("chat_id", chatId);
            payload.put("text", text);
            if (keyboard == Keyboard.SHARE_CONTACT) {
                payload.put("reply_markup", Map.of(
                        "keyboard", List.of(List.of(Map.of(
                                "text", "Поделиться номером",
                                "request_contact", true
                        ))),
                        "resize_keyboard", true,
                        "one_time_keyboard", true
                ));
            } else if (keyboard == Keyboard.REMOVE) {
                payload.put("reply_markup", Map.of("remove_keyboard", true));
            }
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(apiBaseUrl + "/bot" + botToken + "/sendMessage"))
                    .timeout(sendTimeout)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                // Generic status only: never include URL/token/chat ids in errors or logs.
                throw new IllegalStateException(
                        "Telegram sendMessage failed with HTTP " + response.statusCode());
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            // Best-effort reply: the verification outcome is already persisted and
            // must not fail or expose Telegram/token details in logs.
        }
    }
}
