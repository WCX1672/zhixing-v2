package com.zhixing.trade.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderVO(
        String orderNo,
        long courseId,
        String courseName,
        BigDecimal amount,
        Long couponId,
        BigDecimal discount,
        String status,
        LocalDateTime createTime,
        LocalDateTime payTime) {
}