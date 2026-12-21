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

import java.time.LocalDateTime;

/**
 * 积分账户。balance 为可用积分，total 为累计获得（只增不减），排行榜按流水聚合而不是看余额。
 */
@Getter
@Setter
@Entity
@Table(name = "user_points", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id"}))
public class UserPoints {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(length = 32)
    private String nickname;

    @Column(nullable = false)
    private int balance;

    @Column(nullable = false)
    private int total;

    @Column(name = "update_time", nullable = false)
    private LocalDateTime updateTime = LocalDateTime.now();
}