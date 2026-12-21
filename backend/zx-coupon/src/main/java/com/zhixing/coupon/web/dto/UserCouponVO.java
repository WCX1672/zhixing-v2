package com.zhixing.coupon.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 我的优惠券。 */
public record UserCouponVO(long id, long templateId, String title, String type, BigDecimal threshold,
                           BigDecimal discount, String status, LocalDateTime receiveTime,
                           LocalDateTime expireTime, LocalDateTime useTime) {
}