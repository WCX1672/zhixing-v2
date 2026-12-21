package com.zhixing.learning.web.dto;

/** 管理端学习概览。 */
public record LearningSummaryVO(long enrolledCourses, long learningRecords, long finishedLessons) {
}