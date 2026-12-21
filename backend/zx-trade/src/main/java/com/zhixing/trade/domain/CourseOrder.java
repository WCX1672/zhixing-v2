package com.zhixing.trade.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 课程订单。状态机：PRE_PLACED → PAID / CANCELLED，预下单 15 分钟内有效。
 */
@Getter
@Setter
@Entity
@Table(name = "course_order")
public class CourseOrder {

    public static final String PRE_PLACED = "PRE_PLACED";
    public static final String PAID = "PAID";
    public static final String CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_no", nullable = false, unique = true, length = 32)
    private String orderNo;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "course_name", nullable = false, length = 64)
    private String courseName;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    /** 使用的优惠券（可为空），amount 已是优惠后应付金额 */
    @Column(name = "coupon_id")
    private Long couponId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discount = BigDecimal.ZERO;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime = LocalDateTime.now();

    @Column(name = "expire_time", nullable = false)
    private LocalDateTime expireTime;

    @Column(name = "pay_time")
    private LocalDateTime payTime;
}