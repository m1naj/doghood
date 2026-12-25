package com.doghood.community.repo;

import com.doghood.community.domain.CommunityPost;
import com.doghood.community.domain.CommunityPostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityPostRepository extends JpaRepository<CommunityPost, UUID> {

    @Query("""
            select post from CommunityPost post
            where post.cityId = :cityId
              and post.status = :status
              and post.authorId not in :excludedAuthorIds
            """)
    List<CommunityPost> findVisibleFeed(
            @Param("cityId") UUID cityId,
            @Param("status") CommunityPostStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(post) from CommunityPost post
            where post.cityId = :cityId
              and post.status = :status
              and post.authorId not in :excludedAuthorIds
            """)
    long countVisibleFeed(
            @Param("cityId") UUID cityId,
            @Param("status") CommunityPostStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    List<CommunityPost> findAllByAuthorIdOrderByCreatedAtDescIdDesc(UUID authorId);

    @Query("""
            select post from CommunityPost post
            where post.authorId in :authorIds
              and post.status = :status
              and post.authorId not in :excludedAuthorIds
            """)
    List<CommunityPost> findVisibleByAuthors(
            @Param("authorIds") List<UUID> authorIds,
            @Param("status") CommunityPostStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds,
            Pageable pageable
    );

    @Query("""
            select count(post) from CommunityPost post
            where post.authorId in :authorIds
              and post.status = :status
              and post.authorId not in :excludedAuthorIds
            """)
    long countVisibleByAuthors(
            @Param("authorIds") List<UUID> authorIds,
            @Param("status") CommunityPostStatus status,
            @Param("excludedAuthorIds") List<UUID> excludedAuthorIds
    );

    @Query("""
            select post from CommunityPost post
            where post.authorId = :authorId
              and post.status = :status
            """)
    List<CommunityPost> findPublishedByAuthor(
            @Param("authorId") UUID authorId,
            @Param("status") CommunityPostStatus status,
            Pageable pageable
    );

    long countByAuthorIdAndStatus(UUID authorId, CommunityPostStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select post from CommunityPost post where post.id = :id")
    Optional<CommunityPost> findForUpdate(@Param("id") UUID id);
}
