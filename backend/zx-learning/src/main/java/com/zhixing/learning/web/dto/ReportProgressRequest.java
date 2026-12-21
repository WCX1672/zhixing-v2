package com.zhixing.learning.web.dto;

public record ReportProgressRequest(long courseId, long lessonId, int seconds, boolean finished) {
}