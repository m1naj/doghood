package com.doghood.identity.telegram;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the real Bot API JSON payload for the contact-sharing reply: the
 * Telegram button must carry request_contact=true and the localized label
 * «Поделиться номером» (the recording client in integration tests only checks
 * the Keyboard enum, so this covers the actual wire format).
 */
class TelegramBotApiClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"ok\":true,\"result\":{}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus.get(), response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shareContactReplySendsRequestContactKeyboardButton() throws Exception {
        TelegramBotApiClient client = client("TEST_BOT_TOKEN");

        client.sendMessage(777001L, "Нажмите кнопку", TelegramBotClient.Keyboard.SHARE_CONTACT);

        assertThat(lastPath.get()).isEqualTo("/botTEST_BOT_TOKEN/sendMessage");
        JsonNode payload = objectMapper.readTree(lastBody.get());
        assertThat(payload.get("chat_id").asLong()).isEqualTo(777001L);
        assertThat(payload.get("text").asText()).isEqualTo("Нажмите кнопку");
        JsonNode markup = payload.get("reply_markup");
        assertThat(markup.get("resize_keyboard").asBoolean()).isTrue();
        assertThat(markup.get("one_time_keyboard").asBoolean()).isTrue();
        JsonNode button = markup.get("keyboard").get(0).get(0);
        assertThat(button.get("text").asText()).isEqualTo("Поделиться номером");
        assertThat(button.get("request_contact").asBoolean()).isTrue();
    }

    @Test
    void removeKeyboardAndPlainRepliesUseExpectedMarkup() throws Exception {
        TelegramBotApiClient client = client("TEST_BOT_TOKEN");

        client.sendMessage(777002L, "Готово", TelegramBotClient.Keyboard.REMOVE);
        JsonNode removePayload = objectMapper.readTree(lastBody.get());
        assertThat(removePayload.get("reply_markup").get("remove_keyboard").asBoolean()).isTrue();

        client.sendMessage(777002L, "Просто текст", TelegramBotClient.Keyboard.NONE);
        JsonNode plainPayload = objectMapper.readTree(lastBody.get());
        assertThat(plainPayload.has("reply_markup")).isFalse();
    }

    @Test
    void apiErrorStatusIsReportedWithoutLeakingToken() {
        responseStatus.set(400);
        TelegramBotApiClient client = client("SECRET_BOT_TOKEN_123");

        assertThatThrownBy(() -> client.sendMessage(
                777003L, "Текст", TelegramBotClient.Keyboard.SHARE_CONTACT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HTTP 400")
                .hasMessageNotContaining("SECRET_BOT_TOKEN_123")
                .hasMessageNotContaining("777003");
    }

    private TelegramBotApiClient client(String token) {
        return new TelegramBotApiClient(
                token,
                "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(5),
                objectMapper
        );
    }
}
