package com.zhixing.interaction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * 点赞计数。作为缓存失效后的兜底真值，读请求优先走 LikeCounter 内存实现。
 */
@Getter
@Setter
@Entity
@Table(name = "like_counter",
        uniqueConstraints = @UniqueConstraint(columnNames = {"target_type", "target_id"}))
public class LikeCount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "target_type", nullable = false, length = 16)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private long targetId;

    @Column(nullable = false)
    private long count;
}