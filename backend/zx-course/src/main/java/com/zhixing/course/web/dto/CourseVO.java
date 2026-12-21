package com.zhixing.course.web.dto;

import java.math.BigDecimal;

public record CourseVO(long id, String name, String summary, BigDecimal price, int lessonCount,
                       String level, String status) {
}