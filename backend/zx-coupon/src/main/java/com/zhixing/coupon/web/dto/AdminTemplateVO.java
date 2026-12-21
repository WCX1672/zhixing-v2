package com.zhixing.coupon.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 管理端券模板视图：比学员视角多出发行量与剩余库存。 */
public record AdminTemplateVO(long id, String title, String type, BigDecimal threshold, BigDecimal discount,
                              int total, int stock, LocalDateTime beginTime, LocalDateTime endTime,
                              String status) {
}