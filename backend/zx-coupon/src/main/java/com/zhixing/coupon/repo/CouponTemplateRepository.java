package com.zhixing.coupon.repo;

import com.zhixing.coupon.domain.CouponTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CouponTemplateRepository extends JpaRepository<CouponTemplate, Long> {

    List<CouponTemplate> findByStatusOrderByIdAsc(String status);

    List<CouponTemplate> findAllByOrderByIdAsc();
}