package com.zhixing.coupon.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 管理端券模板新增/编辑请求。字段为空表示不改。 */
public record AdminTemplateRequest(String title, String type, BigDecimal threshold, BigDecimal discount,
                                   Integer total, Integer stock, LocalDateTime beginTime,
                                   LocalDateTime endTime, String status) {
}