package com.doghood.moderation.repo;

import com.doghood.moderation.domain.ModerationAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ModerationActionRepository extends JpaRepository<ModerationAction, UUID> {
}
