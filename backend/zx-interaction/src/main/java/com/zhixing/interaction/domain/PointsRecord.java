package com.zhixing.interaction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 积分流水。biz_no 是业务幂等键（如 LESSON:12、ORDER:ZX...），
 * 同一用户同一业务单号只会记一次，重试与重复上报都不会重复加积分。
 */
@Getter
@Setter
@Entity
@Table(name = "points_record",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "biz_no"}),
        indexes = @Index(name = "idx_points_user_time", columnList = "user_id,create_time"))
public class PointsRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "biz_no", nullable = false, length = 64)
    private String bizNo;

    @Column(nullable = false, length = 64)
    private String reason;

    @Column(nullable = false)
    private int change;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime = LocalDateTime.now();
}