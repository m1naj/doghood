package com.doghood.blocks.service;

import com.doghood.blocks.api.dto.BlockResponse;
import com.doghood.blocks.api.dto.CreateBlockRequest;
import com.doghood.blocks.api.exception.BlockAlreadyExistsException;
import com.doghood.blocks.api.exception.BlockNotFoundException;
import com.doghood.blocks.api.exception.BlockOwnContentException;
import com.doghood.blocks.api.exception.BlockTargetNotFoundException;
import com.doghood.blocks.domain.BlockTargetType;
import com.doghood.blocks.domain.UserBlock;
import com.doghood.blocks.repo.UserBlockRepository;
import com.doghood.common.safety.BlockTargetInfo;
import com.doghood.community.service.CommunityCommentService;
import com.doghood.community.service.CommunityPostService;
import com.doghood.lostpets.service.LostPetReportService;
import com.doghood.pets.service.DogService;
import com.doghood.placecomments.service.PlaceCommentService;
import com.doghood.platform.ratelimit.RateLimitRule;
import com.doghood.platform.ratelimit.RateLimitService;
import com.doghood.reviews.service.ReviewService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class UserBlockService {

    private final UserBlockRepository blocks;
    private final CommunityPostService communityPosts;
    private final CommunityCommentService communityComments;
    private final LostPetReportService lostPetReports;
    private final ReviewService reviews;
    private final PlaceCommentService placeComments;
    private final DogService dogs;
    private final RateLimitService rateLimits;
    private final ApplicationEventPublisher events;

    public UserBlockService(
            UserBlockRepository blocks,
            CommunityPostService communityPosts,
            CommunityCommentService communityComments,
            LostPetReportService lostPetReports,
            ReviewService reviews,
            PlaceCommentService placeComments,
            DogService dogs,
            RateLimitService rateLimits,
            ApplicationEventPublisher events
    ) {
        this.blocks = blocks;
        this.communityPosts = communityPosts;
        this.communityComments = communityComments;
        this.lostPetReports = lostPetReports;
        this.reviews = reviews;
        this.placeComments = placeComments;
        this.dogs = dogs;
        this.rateLimits = rateLimits;
        this.events = events;
    }

    @Transactional
    public BlockResponse block(UUID blockerId, CreateBlockRequest request) {
        rateLimits.enforce(RateLimitRule.BLOCK_USER, "user", blockerId.toString());
        if (request == null || request.targetType() == null || request.targetId() == null) {
            throw new BlockTargetNotFoundException();
        }
        BlockTargetInfo target = findTarget(request.targetType(), request.targetId())
                .filter(BlockTargetInfo::blockable)
                .orElseThrow(BlockTargetNotFoundException::new);
        if (target.authorId().equals(blockerId)) {
            throw new BlockOwnContentException();
        }
        if (blocks.existsByBlockerIdAndBlockedId(blockerId, target.authorId())) {
            throw new BlockAlreadyExistsException();
        }
        UserBlock block = new UserBlock(
                UUID.randomUUID(),
                blockerId,
                target.authorId(),
                request.targetType(),
                target.id(),
                Instant.now().truncatedTo(ChronoUnit.MICROS)
        );
        try {
            blocks.saveAndFlush(block);
        } catch (DataIntegrityViolationException exception) {
            throw new BlockAlreadyExistsException();
        }
        events.publishEvent(new UserBlockedEvent(blockerId, target.authorId()));
        return BlockResponse.from(block);
    }

    @Transactional(readOnly = true)
    public List<BlockResponse> list(UUID blockerId) {
        return blocks.findAllByBlockerIdOrderByCreatedAtDescIdDesc(blockerId).stream()
                .map(BlockResponse::from)
                .toList();
    }

    @Transactional
    public void unblock(UUID blockerId, UUID blockId) {
        UserBlock block = blocks.findById(blockId)
                .filter(candidate -> candidate.getBlockerId().equals(blockerId))
                .orElseThrow(BlockNotFoundException::new);
        blocks.delete(block);
    }

    private java.util.Optional<BlockTargetInfo> findTarget(BlockTargetType type, UUID targetId) {
        return switch (type) {
            case COMMUNITY_POST -> communityPosts.getBlockTarget(targetId);
            case LOST_PET_REPORT -> lostPetReports.getBlockTarget(targetId);
            case PLACE_REVIEW -> reviews.getBlockTarget(targetId);
            case PLACE_COMMENT -> placeComments.getBlockTarget(targetId);
            case PUBLIC_DOG_CARD -> dogs.getBlockTarget(targetId);
            case COMMUNITY_COMMENT -> communityComments.getBlockTarget(targetId);
        };
    }
}
