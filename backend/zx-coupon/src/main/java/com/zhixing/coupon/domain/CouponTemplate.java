package com.zhixing.coupon.domain;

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
 * 优惠券模板。库存是「剩余可领数量」，领取时先在内存原子扣减，落库时再同步扣减。
 */
@Getter
@Setter
@Entity
@Table(name = "coupon_template")
public class CouponTemplate {

    /** 满减券：减免 discount 元 */
    public static final String TYPE_CASH = "CASH";
    /** 折扣券：discount 存折扣率，0.90 表示九折 */
    public static final String TYPE_DISCOUNT = "DISCOUNT";

    public static final String STATUS_ON = "ON";
    public static final String STATUS_OFF = "OFF";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String title;

    @Column(nullable = false, length = 16)
    private String type = TYPE_CASH;

    /** 使用门槛：订单金额需达到该值 */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal threshold = BigDecimal.ZERO;

    /** 满减金额，或折扣率（0~1） */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discount = BigDecimal.ZERO;

    /** 发行总量 */
    @Column(nullable = false)
    private int total;

    /** 剩余可领数量（真实库存，内存缓存只是它的前置闸门） */
    @Column(nullable = false)
    private int stock;

    @Column(name = "begin_time", nullable = false)
    private LocalDateTime beginTime = LocalDateTime.now().minusDays(1);

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime = LocalDateTime.now().plusDays(30);

    @Column(nullable = false, length = 16)
    private String status = STATUS_ON;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime = LocalDateTime.now();

    public boolean receivable(LocalDateTime now) {
        return STATUS_ON.equals(status) && !now.isBefore(beginTime) && !now.isAfter(endTime) && stock > 0;
    }
}