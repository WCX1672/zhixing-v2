package com.zhixing.learning.web.dto;

/** 单节课的进度，供播放页渲染每节课的状态。 */
public record LessonProgressVO(long lessonId, int progressSeconds, boolean finished) {
}