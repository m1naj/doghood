package com.doghood.moderation.repo;

import com.doghood.moderation.domain.ModerationTargetType;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Union queue over pending suggestions, reviews and lost-pet reports. Ordering
 * is oldest first with id as a deterministic tiebreaker so paging is stable.
 */
@Repository
public class ModerationQueueRepository {

    public record QueueRef(ModerationTargetType type, UUID id) {
    }

    private final EntityManager entityManager;

    public ModerationQueueRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @SuppressWarnings("unchecked")
    public List<QueueRef> findQueue(ModerationTargetType type, int limit, int offset) {
        String sql;
        if (type == null) {
            sql = """
                    SELECT item_type, item_id FROM (
                        SELECT 'PLACE_SUGGESTION'::varchar AS item_type, id AS item_id, created_at
                        FROM place_suggestions
                        WHERE status = 'PENDING'
                        UNION ALL
                        SELECT 'PLACE_REVIEW'::varchar AS item_type, id AS item_id, created_at
                        FROM place_reviews
                        WHERE moderation_status = 'NEEDS_REVIEW'
                        UNION ALL
                        SELECT 'LOST_PET_REPORT'::varchar AS item_type, id AS item_id, created_at
                        FROM lost_pet_reports
                        WHERE status = 'NEEDS_REVIEW'
                    ) queue_items
                    ORDER BY queue_items.created_at ASC, queue_items.item_id ASC
                    LIMIT :limit OFFSET :offset
                    """;
        } else if (type == ModerationTargetType.PLACE_SUGGESTION) {
            sql = """
                    SELECT 'PLACE_SUGGESTION'::varchar AS item_type, id AS item_id
                    FROM place_suggestions
                    WHERE status = 'PENDING'
                    ORDER BY created_at ASC, id ASC
                    LIMIT :limit OFFSET :offset
                    """;
        } else if (type == ModerationTargetType.PLACE_REVIEW) {
            sql = """
                    SELECT 'PLACE_REVIEW'::varchar AS item_type, id AS item_id
                    FROM place_reviews
                    WHERE moderation_status = 'NEEDS_REVIEW'
                    ORDER BY created_at ASC, id ASC
                    LIMIT :limit OFFSET :offset
                    """;
        } else {
            sql = """
                    SELECT 'LOST_PET_REPORT'::varchar AS item_type, id AS item_id
                    FROM lost_pet_reports
                    WHERE status = 'NEEDS_REVIEW'
                    ORDER BY created_at ASC, id ASC
                    LIMIT :limit OFFSET :offset
                    """;
        }

        List<Object[]> rows = entityManager.createNativeQuery(sql)
                .setParameter("limit", limit)
                .setParameter("offset", offset)
                .getResultList();
        List<QueueRef> result = new ArrayList<>();
        for (Object[] row : rows) {
            ModerationTargetType rowType = ModerationTargetType.valueOf(String.valueOf(row[0]));
            UUID id = row[1] instanceof UUID uuid ? uuid : UUID.fromString(String.valueOf(row[1]));
            result.add(new QueueRef(rowType, id));
        }
        return result;
    }

    public long countQueue(ModerationTargetType type) {
        String sql;
        if (type == null) {
            sql = """
                    SELECT (SELECT count(*) FROM place_suggestions WHERE status = 'PENDING')
                         + (SELECT count(*) FROM place_reviews WHERE moderation_status = 'NEEDS_REVIEW')
                         + (SELECT count(*) FROM lost_pet_reports WHERE status = 'NEEDS_REVIEW')
                    """;
        } else if (type == ModerationTargetType.PLACE_SUGGESTION) {
            sql = "SELECT count(*) FROM place_suggestions WHERE status = 'PENDING'";
        } else if (type == ModerationTargetType.PLACE_REVIEW) {
            sql = "SELECT count(*) FROM place_reviews WHERE moderation_status = 'NEEDS_REVIEW'";
        } else {
            sql = "SELECT count(*) FROM lost_pet_reports WHERE status = 'NEEDS_REVIEW'";
        }
        Object result = entityManager.createNativeQuery(sql).getSingleResult();
        return ((Number) result).longValue();
    }
}
