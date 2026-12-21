package com.zhixing.trade.web.dto;

/** couponId 可选：为空表示不使用优惠券。 */
public record PreOrderRequest(long courseId, Long couponId) {
}