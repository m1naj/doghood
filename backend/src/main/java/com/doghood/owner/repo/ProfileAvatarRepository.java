package com.doghood.owner.repo;

import com.doghood.owner.domain.ProfileAvatar;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ProfileAvatarRepository extends JpaRepository<ProfileAvatar, java.util.UUID> {

    List<ProfileAvatar> findAllByUserIdIn(Collection<java.util.UUID> userIds);
}
