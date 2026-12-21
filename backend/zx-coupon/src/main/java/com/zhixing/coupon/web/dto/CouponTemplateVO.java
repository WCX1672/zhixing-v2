package com.zhixing.coupon.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 可领取的优惠券模板（含当前用户是否已领）。 */
public record CouponTemplateVO(long id, String title, String type, BigDecimal threshold, BigDecimal discount,
                               int remaining, LocalDateTime beginTime, LocalDateTime endTime, boolean received) {
}