package com.zhixing.learning.web.dto;

import java.util.List;

public record MyProgressVO(List<CourseProgressVO> courses, int totalLessons, int learnedLessons) {
}