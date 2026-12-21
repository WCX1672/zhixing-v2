package com.zhixing.interaction.repo;

import com.zhixing.interaction.domain.UserLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserLikeRepository extends JpaRepository<UserLike, Long> {

    boolean existsByUserIdAndTargetTypeAndTargetId(long userId, String targetType, long targetId);

    long countByTargetTypeAndTargetId(String targetType, long targetId);

    /** 返回删除条数：0 表示本来就没点过赞，计数不应该再减。 */
    @Modifying
    @Transactional
    @Query("delete from UserLike l where l.userId = :userId and l.targetType = :targetType "
            + "and l.targetId = :targetId")
    int deleteLike(@Param("userId") long userId, @Param("targetType") String targetType,
                   @Param("targetId") long targetId);
}