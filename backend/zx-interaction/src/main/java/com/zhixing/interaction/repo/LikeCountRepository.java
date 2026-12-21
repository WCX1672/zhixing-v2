package com.zhixing.interaction.repo;

import com.zhixing.interaction.domain.LikeCount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LikeCountRepository extends JpaRepository<LikeCount, Long> {

    Optional<LikeCount> findByTargetTypeAndTargetId(String targetType, long targetId);
}