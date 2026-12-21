package com.zhixing.learning.repo;

import com.zhixing.learning.domain.LearningRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LearningRecordRepository extends JpaRepository<LearningRecord, Long> {

    List<LearningRecord> findByUserId(long userId);

    Optional<LearningRecord> findByUserIdAndLessonId(long userId, long lessonId);

    long countByFinished(boolean finished);
}