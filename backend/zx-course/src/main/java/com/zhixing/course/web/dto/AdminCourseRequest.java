package com.zhixing.course.web.dto;

import java.math.BigDecimal;

/** 管理端课程新增/编辑请求。status 为 ON/OFF，为空则保持原值。 */
public record AdminCourseRequest(String name, String summary, BigDecimal price, Integer lessonCount,
                                 String level, String status) {
}