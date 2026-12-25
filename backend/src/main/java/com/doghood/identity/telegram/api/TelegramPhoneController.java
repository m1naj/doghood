package com.doghood.identity.telegram.api;

import com.doghood.common.security.AuthenticatedUser;
import com.doghood.identity.telegram.api.dto.TelegramStartResponse;
import com.doghood.identity.telegram.api.dto.TelegramStatusResponse;
import com.doghood.identity.telegram.service.TelegramPhoneService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/phone/telegram")
public class TelegramPhoneController {

    private final TelegramPhoneService phones;

    public TelegramPhoneController(TelegramPhoneService phones) {
        this.phones = phones;
    }

    @PostMapping("/start")
    public TelegramStartResponse start(@AuthenticationPrincipal AuthenticatedUser user) {
        return phones.start(user.userId());
    }

    @GetMapping("/status")
    public TelegramStatusResponse status(@AuthenticationPrincipal AuthenticatedUser user) {
        return phones.status(user.userId());
    }
}
