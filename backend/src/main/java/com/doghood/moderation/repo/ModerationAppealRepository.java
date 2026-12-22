package com.doghood.moderation.repo;

import com.doghood.moderation.domain.ModerationAppeal;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModerationAppealRepository extends JpaRepository<ModerationAppeal, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select appeal from ModerationAppeal appeal where appeal.id = :id")
    Optional<ModerationAppeal> findForUpdate(@Param("id") UUID id);

    boolean existsByTargetTypeAndTargetId(com.doghood.moderation.domain.ModerationTargetType targetType, UUID targetId);

    List<ModerationAppeal> findAllByAppellantIdOrderByCreatedAtDescIdDesc(UUID appellantId);
}
