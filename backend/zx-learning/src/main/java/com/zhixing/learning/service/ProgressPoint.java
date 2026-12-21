package com.zhixing.learning.service;

import java.time.LocalDateTime;

/**
 * 一次进度上报。缓存与落库共用同一结构，避免转换开销。
 */
public record ProgressPoint(
        long userId,
        long courseId,
        long lessonId,
        int progressSeconds,
        boolean finished,
        LocalDateTime updateTime) {
}