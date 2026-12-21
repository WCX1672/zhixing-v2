package com.zhixing.trade.web.dto;

import java.math.BigDecimal;

/** 管理端订单概览：总收入只统计已支付订单。 */
public record OrderSummaryVO(long totalOrders, long paidOrders, BigDecimal revenue) {
}