package com.zhixing.trade.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 预下单结果：只锁定价格与课程，不扣费，需要用户二次确认。 */
public record PreOrderVO(
        String orderNo,
        long courseId,
        String courseName,
        BigDecimal amount,
        Long couponId,
        BigDecimal discount,
        LocalDateTime expireTime) {
}