package com.zhixing.learning.web.dto;

public record LessonVO(long id, long courseId, String name, int seq, int durationSeconds) {
}