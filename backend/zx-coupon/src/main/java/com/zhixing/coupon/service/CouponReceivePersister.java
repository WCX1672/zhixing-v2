package com.zhixing.coupon.service;

import com.zhixing.coupon.domain.CouponTemplate;
import com.zhixing.coupon.domain.UserCoupon;
import com.zhixing.coupon.repo.CouponTemplateRepository;
import com.zhixing.coupon.repo.UserCouponRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 领取落库动作：写用户券 + 扣减模板真实库存，放在同一个事务里。
 */
@Component
public class CouponReceivePersister {

    private final UserCouponRepository userCouponRepository;
    private final CouponTemplateRepository templateRepository;

    public CouponReceivePersister(UserCouponRepository userCouponRepository,
                                  CouponTemplateRepository templateRepository) {
        this.userCouponRepository = userCouponRepository;
        this.templateRepository = templateRepository;
    }

    @Transactional
    public void persist(UserCoupon coupon) {
        userCouponRepository.save(coupon);
        templateRepository.findById(coupon.getTemplateId()).ifPresent(template -> {
            template.setStock(Math.max(template.getStock() - 1, 0));
            templateRepository.save(template);
        });
    }

    @Transactional
    public void markUsed(UserCoupon coupon) {
        userCouponRepository.save(coupon);
    }
}