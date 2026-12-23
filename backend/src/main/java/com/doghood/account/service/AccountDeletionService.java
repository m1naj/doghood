package com.doghood.account.service;

import com.doghood.account.api.dto.DeleteAccountRequest;
import com.doghood.account.api.exception.AccountNotFoundException;
import com.doghood.account.api.exception.DeleteConfirmationException;
import com.doghood.account.api.exception.InvalidPasswordException;
import com.doghood.account.repo.AccountErasureRepository;
import com.doghood.attachments.storage.S3StorageService;
import com.doghood.identity.domain.AppUser;
import com.doghood.identity.repo.AppUserRepository;
import com.doghood.moderation.domain.ModerationActionType;
import com.doghood.moderation.domain.ModerationTargetType;
import com.doghood.moderation.service.AuditLogService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Immediate personal-data erasure. Owned rows and private storage objects are
 * removed in/after the transaction; the app_users row becomes a non-personal
 * tombstone id so anonymized audit/foreign-key references stay valid without
 * exposing the original email or allowing login. An ACCOUNT_DELETED audit row
 * keeps only UUIDs and a timestamp.
 */
@Service
public class AccountDeletionService {

    public static final String CONFIRMATION_PHRASE = "УДАЛИТЬ";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AccountErasureRepository erasure;
    private final S3StorageService storage;
    private final AuditLogService audit;

    public AccountDeletionService(
            AppUserRepository users,
            PasswordEncoder passwordEncoder,
            AccountErasureRepository erasure,
            S3StorageService storage,
            AuditLogService audit
    ) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.erasure = erasure;
        this.storage = storage;
        this.audit = audit;
    }

    @Transactional
    public void deleteAccount(UUID userId, DeleteAccountRequest request) {
        String confirmation = request.confirmation() == null ? "" : request.confirmation().trim();
        if (!CONFIRMATION_PHRASE.equals(confirmation)) {
            throw new DeleteConfirmationException();
        }
        AppUser user = users.findByIdForUpdate(userId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(AccountNotFoundException::new);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidPasswordException();
        }

        List<String> storageKeys = erasure.findStorageKeys(userId);
        String originalEmail = user.getEmail();
        erasure.eraseOwnedContent(userId, originalEmail);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String placeholderEmail = "deleted+" + userId + "@deleted.invalid";
        // Random unguessable BCrypt hash: no one can authenticate as the tombstone.
        String tombstoneHash = passwordEncoder.encode(UUID.randomUUID().toString());
        user.tombstone(placeholderEmail, tombstoneHash, now);
        users.save(user);
        audit.record(
                userId,
                ModerationActionType.ACCOUNT_DELETED,
                ModerationTargetType.USER,
                userId,
                null,
                now
        );
        deleteStorageAfterCommit(storageKeys);
    }

    private void deleteStorageAfterCommit(List<String> storageKeys) {
        List<String> distinctKeys = storageKeys.stream().filter(key -> key != null && !key.isBlank()).distinct().toList();
        if (distinctKeys.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    for (String key : distinctKeys) {
                        storage.deleteQuietly(key);
                    }
                }
            });
        } else {
            for (String key : distinctKeys) {
                storage.deleteQuietly(key);
            }
        }
    }
}
