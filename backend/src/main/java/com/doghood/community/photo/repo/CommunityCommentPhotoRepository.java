package com.doghood.community.photo.repo;

import com.doghood.community.photo.domain.CommunityCommentPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityCommentPhotoRepository extends JpaRepository<CommunityCommentPhoto, UUID> {

    @Query("""
            select photo from CommunityCommentPhoto photo
            where photo.commentId in :commentIds
            order by photo.createdAt asc, photo.id asc
            """)
    List<CommunityCommentPhoto> findAllByCommentIds(@Param("commentIds") Collection<UUID> commentIds);

    List<CommunityCommentPhoto> findAllByCommentId(UUID commentId);

    Optional<CommunityCommentPhoto> findByIdAndCommentId(UUID id, UUID commentId);

    long countByCommentId(UUID commentId);
}
