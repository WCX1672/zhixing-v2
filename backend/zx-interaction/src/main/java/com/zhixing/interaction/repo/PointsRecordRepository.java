package com.zhixing.interaction.repo;

import com.zhixing.interaction.domain.PointsRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PointsRecordRepository extends JpaRepository<PointsRecord, Long> {

    boolean existsByUserIdAndBizNo(long userId, String bizNo);

    List<PointsRecord> findByUserIdOrderByIdDesc(long userId);

    /** 周期内按用户聚合，用于排行榜。 */
    @Query("select r.userId as userId, sum(r.change) as points from PointsRecord r "
            + "where r.change > 0 and r.createTime >= :start group by r.userId order by sum(r.change) desc")
    List<UserPointSum> sumSince(@Param("start") LocalDateTime start);

    @Query("select r.userId as userId, sum(r.change) as points from PointsRecord r "
            + "where r.change > 0 group by r.userId order by sum(r.change) desc")
    List<UserPointSum> sumAll();

    interface UserPointSum {
        long getUserId();

        long getPoints();
    }
}