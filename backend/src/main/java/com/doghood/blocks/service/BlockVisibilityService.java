package com.doghood.blocks.service;

import com.doghood.blocks.repo.UserBlockRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Read-only visibility helper shared by community feed queries and community
 * notifications. A block is mutual for visibility: both the blocker and the
 * blocked user are hidden from each other.
 */
@Service
public class BlockVisibilityService {

    private final UserBlockRepository blocks;

    public BlockVisibilityService(UserBlockRepository blocks) {
        this.blocks = blocks;
    }

    @Transactional(readOnly = true)
    public Set<UUID> hiddenAuthorIds(UUID viewerId) {
        if (viewerId == null) {
            return Set.of();
        }
        Set<UUID> hidden = new HashSet<>(blocks.findBlockedIds(viewerId));
        hidden.addAll(blocks.findBlockerIds(viewerId));
        hidden.remove(viewerId);
        return hidden;
    }
}
