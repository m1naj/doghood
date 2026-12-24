package com.doghood.identity.phone;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PhoneVerificationCodeRepository extends JpaRepository<PhoneVerificationCode, UUID> {

    Optional<PhoneVerificationCode> findFirstByUserIdAndPhoneE164AndUsedAtIsNullOrderByCreatedAtDescIdDesc(
            UUID userId,
            String phoneE164
    );

    @Modifying
    @Query("delete from PhoneVerificationCode code where code.userId = :userId and code.usedAt is null")
    void deleteUnusedByUserId(@Param("userId") UUID userId);
}
