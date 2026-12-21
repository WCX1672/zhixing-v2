package com.zhixing.interaction.repo;

import com.zhixing.interaction.domain.UserPoints;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserPointsRepository extends JpaRepository<UserPoints, Long> {

    Optional<UserPoints> findByUserId(long userId);

    List<UserPoints> findByUserIdIn(List<Long> userIds);
}