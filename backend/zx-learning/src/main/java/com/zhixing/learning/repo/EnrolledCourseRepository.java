package com.zhixing.learning.repo;

import com.zhixing.learning.domain.EnrolledCourse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EnrolledCourseRepository extends JpaRepository<EnrolledCourse, Long> {

    List<EnrolledCourse> findByUserId(long userId);

    Optional<EnrolledCourse> findByUserIdAndCourseId(long userId, long courseId);
}