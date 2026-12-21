package com.zhixing.coupon.web.dto;

import java.math.BigDecimal;

/** 下单试算请求：传订单原始金额，返回优惠与应付。 */
public record CouponPreviewRequest(BigDecimal amount) {
}