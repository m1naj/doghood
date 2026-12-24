package com.doghood.household.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class HouseholdConfig {

    public HouseholdConfig(
            @Value("${doghood.household.invite-ttl:PT168H}") Duration inviteTtl,
            @Value("${doghood.household.invite-url-base:http://localhost:3000/family}") String inviteUrlBase
    ) {
        if (inviteTtl == null || inviteTtl.isZero() || inviteTtl.isNegative()
                || inviteTtl.compareTo(Duration.ofDays(30)) > 0) {
            throw new IllegalArgumentException(
                    "doghood.household.invite-ttl must be positive and at most 30 days");
        }
        String base = inviteUrlBase == null ? "" : inviteUrlBase.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (base.isEmpty() || !(base.startsWith("http://") || base.startsWith("https://"))) {
            throw new IllegalArgumentException(
                    "doghood.household.invite-url-base must be an http(s) URL");
        }
    }
}
