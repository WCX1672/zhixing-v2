package com.zhixing.trade.repo;

import com.zhixing.trade.domain.CourseOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface CourseOrderRepository extends JpaRepository<CourseOrder, Long> {

    List<CourseOrder> findByUserIdOrderByIdDesc(long userId);

    Optional<CourseOrder> findByOrderNoAndUserId(String orderNo, long userId);

    boolean existsByUserIdAndCourseIdAndStatus(long userId, long courseId, String status);

    long countByStatus(String status);

    @Query("select coalesce(sum(o.amount), 0) from CourseOrder o where o.status = :status")
    BigDecimal sumAmountByStatus(String status);

    List<CourseOrder> findTop20ByOrderByIdDesc();
}