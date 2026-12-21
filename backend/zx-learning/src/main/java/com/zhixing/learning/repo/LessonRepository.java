package com.zhixing.learning.repo;

import com.zhixing.learning.domain.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LessonRepository extends JpaRepository<Lesson, Long> {

    List<Lesson> findByCourseIdOrderBySeqAsc(long courseId);
}