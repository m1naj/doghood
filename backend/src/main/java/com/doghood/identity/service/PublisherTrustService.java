package com.doghood.identity.service;

import com.doghood.identity.domain.AppUser;
import com.doghood.identity.repo.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Read-side port for the trusted-publisher flag used by publishing services. */
@Service
public class PublisherTrustService {

    private final AppUserRepository users;

    public PublisherTrustService(AppUserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public boolean isTrusted(UUID userId) {
        if (userId == null) {
            return false;
        }
        return users.findById(userId)
                .filter(user -> !user.isDeleted() && user.isEnabled())
                .map(AppUser::isTrustedPublisher)
                .orElse(false);
    }
}
