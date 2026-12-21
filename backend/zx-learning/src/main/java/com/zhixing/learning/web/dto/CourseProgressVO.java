package com.zhixing.learning.web.dto;

import java.time.LocalDateTime;

/** 单门课程的学习进度。percent 以「已学课时 / 总课时」计算。 */
public record CourseProgressVO(
        long courseId,
        String courseName,
        int totalLessons,
        int learnedLessons,
        int percent,
        String lastLessonName,
        LocalDateTime updateTime) {
}