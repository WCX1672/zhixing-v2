package com.zhixing.coupon.repo;

import com.zhixing.coupon.domain.UserCoupon;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserCouponRepository extends JpaRepository<UserCoupon, Long> {

    List<UserCoupon> findByUserIdOrderByIdDesc(long userId);

    List<UserCoupon> findByUserIdAndStatusOrderByIdDesc(long userId, String status);

    boolean existsByUserIdAndTemplateId(long userId, long templateId);

    Optional<UserCoupon> findByIdAndUserId(long id, long userId);
}