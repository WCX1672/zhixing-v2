package com.zhixing.learning.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 我的课程。下单成功后由交易域调用写入，课程名做快照以便进度页不依赖课程服务。
 */
@Getter
@Setter
@Entity
@Table(name = "enrolled_course", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "course_id"}))
public class EnrolledCourse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "course_name", nullable = false, length = 64)
    private String courseName;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime = LocalDateTime.now();
}