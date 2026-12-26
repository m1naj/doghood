package com.doghood.owner.repo;

import com.doghood.owner.domain.AuthorFollow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AuthorFollowRepository extends JpaRepository<AuthorFollow, UUID> {

    boolean existsByFollowerIdAndFolloweeId(UUID followerId, UUID followeeId);

    long countByFolloweeId(UUID followeeId);

    long countByFollowerId(UUID followerId);

    @Query("select follow.followeeId from AuthorFollow follow where follow.followerId = :followerId")
    List<UUID> findFolloweeIdsByFollowerId(@Param("followerId") UUID followerId);

    @Query("""
            select follow.followerId from AuthorFollow follow
            where follow.followeeId = :followeeId
            order by follow.createdAt desc, follow.id desc
            """)
    List<UUID> findFollowerIdsByFolloweeId(@Param("followeeId") UUID followeeId);

    @Query("""
            select follow.followeeId from AuthorFollow follow
            where follow.followerId = :followerId
            order by follow.createdAt desc, follow.id desc
            """)
    List<UUID> findOrderedFolloweeIdsByFollowerId(@Param("followerId") UUID followerId);

    @Modifying
    @Query(value = """
            INSERT INTO author_follows (id, follower_id, followee_id, created_at)
            VALUES (:id, :followerId, :followeeId, :createdAt)
            ON CONFLICT (follower_id, followee_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("followerId") UUID followerId,
            @Param("followeeId") UUID followeeId,
            @Param("createdAt") java.sql.Timestamp createdAt
    );

    @Modifying
    @Query("""
            delete from AuthorFollow follow
            where follow.followerId = :followerId and follow.followeeId = :followeeId
            """)
    int deletePair(@Param("followerId") UUID followerId, @Param("followeeId") UUID followeeId);

    @Modifying
    @Query("""
            delete from AuthorFollow follow
            where (follow.followerId = :first and follow.followeeId = :second)
               or (follow.followerId = :second and follow.followeeId = :first)
            """)
    int deleteBothDirections(@Param("first") UUID first, @Param("second") UUID second);
}
