package com.zhixing.coupon.web.dto;

/** 管理端给指定用户发券。 */
public record GrantCouponRequest(long userId, long templateId) {
}