package com.zhixing.course.repo;

import com.zhixing.course.domain.Course;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, Long> {

    Page<Course> findByStatus(String status, Pageable pageable);

    Page<Course> findByStatusAndNameContaining(String status, String keyword, Pageable pageable);
}