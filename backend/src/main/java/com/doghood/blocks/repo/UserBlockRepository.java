package com.doghood.blocks.repo;

import com.doghood.blocks.domain.UserBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UserBlockRepository extends JpaRepository<UserBlock, UUID> {

    boolean existsByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);

    List<UserBlock> findAllByBlockerIdOrderByCreatedAtDescIdDesc(UUID blockerId);

    @Query("select block.blockedId from UserBlock block where block.blockerId = :userId")
    List<UUID> findBlockedIds(@Param("userId") UUID userId);

    @Query("select block.blockerId from UserBlock block where block.blockedId = :userId")
    List<UUID> findBlockerIds(@Param("userId") UUID userId);
}
