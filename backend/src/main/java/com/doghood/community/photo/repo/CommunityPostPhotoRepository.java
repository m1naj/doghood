package com.doghood.community.photo.repo;

import com.doghood.community.photo.domain.CommunityPostPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityPostPhotoRepository extends JpaRepository<CommunityPostPhoto, UUID> {

    @Query("""
            select photo from CommunityPostPhoto photo
            where photo.postId in :postIds
            order by photo.createdAt asc, photo.id asc
            """)
    List<CommunityPostPhoto> findAllByPostIds(@Param("postIds") Collection<UUID> postIds);

    List<CommunityPostPhoto> findAllByPostId(UUID postId);

    Optional<CommunityPostPhoto> findByIdAndPostId(UUID id, UUID postId);

    long countByPostId(UUID postId);
}
