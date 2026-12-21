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
 * 课时学习记录。一个用户一个课时只有一行，进度只增不减。
 */
@Getter
@Setter
@Entity
@Table(name = "learning_record", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "lesson_id"}))
public class LearningRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "lesson_id", nullable = false)
    private long lessonId;

    @Column(name = "progress_seconds", nullable = false)
    private int progressSeconds;

    @Column(nullable = false)
    private boolean finished;

    @Column(name = "update_time", nullable = false)
    private LocalDateTime updateTime = LocalDateTime.now();
}