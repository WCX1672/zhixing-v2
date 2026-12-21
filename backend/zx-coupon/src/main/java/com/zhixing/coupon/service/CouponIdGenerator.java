package com.zhixing.coupon.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 轻量券 ID 生成器：毫秒时间戳左移 10 位 + 自增序列，单机单调递增且不易碰撞。
 * 集群部署时替换为雪花算法（含 workerId），接口不变。
 */
@Component
public class CouponIdGenerator {

    private static final long SEQUENCE_MASK = 0x3FFL;

    private final AtomicLong sequence = new AtomicLong();

    public long next() {
        long timestamp = System.currentTimeMillis();
        long seq = sequence.incrementAndGet() & SEQUENCE_MASK;
        return (timestamp << 10) | seq;
    }
}