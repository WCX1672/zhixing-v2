package com.zhixing.learning.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 课时。学习域自持课表快照，不反向依赖课程服务，避免播放链路跨服务阻塞。
 */
@Getter
@Setter
@Entity
@Table(name = "lesson")
public class Lesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(nullable = false, length = 64)
    private String name;

    /** 课内顺序，从 1 开始 */
    @Column(name = "seq_no", nullable = false)
    private int seq;

    /** 时长（秒） */
    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;
}