package com.doghood.identity.telegram.api;

import com.doghood.identity.telegram.service.TelegramWebhookService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/telegram")
public class TelegramWebhookController {

    private final TelegramWebhookService webhooks;

    public TelegramWebhookController(TelegramWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Boolean>> webhook(
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secret,
            @RequestBody JsonNode update
    ) {
        webhooks.handle(secret, update);
        return ResponseEntity.ok(Map.of("ok", true));
    }
}
