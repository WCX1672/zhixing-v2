package com.zhixing.learning.service;

import com.zhixing.learning.domain.LearningRecord;
import com.zhixing.learning.repo.LearningRecordRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 进度落库动作：把缓存里的最新进度合并进学习记录。
 * <p>
 * 内存实现与 Redis 实现共用这段逻辑，取「已记录时长的最大值」，
 * 乱序上报或重复上报都不会把进度改小。
 */
@Component
public class ProgressWriter {

    private final LearningRecordRepository repository;

    public ProgressWriter(LearningRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void flush(ProgressPoint point) {
        LearningRecord record = repository.findByUserIdAndLessonId(point.userId(), point.lessonId())
                .orElseGet(() -> {
                    LearningRecord created = new LearningRecord();
                    created.setUserId(point.userId());
                    created.setCourseId(point.courseId());
                    created.setLessonId(point.lessonId());
                    return created;
                });
        record.setProgressSeconds(Math.max(record.getProgressSeconds(), point.progressSeconds()));
        record.setFinished(record.isFinished() || point.finished());
        record.setUpdateTime(LocalDateTime.now());
        repository.save(record);
    }
}