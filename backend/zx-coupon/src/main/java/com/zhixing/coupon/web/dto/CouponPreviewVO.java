package com.zhixing.coupon.web.dto;

import java.math.BigDecimal;

/** 优惠试算结果。payable = amount - discount，最低为 0。 */
public record CouponPreviewVO(long couponId, String title, BigDecimal amount, BigDecimal discount,
                              BigDecimal payable) {
}