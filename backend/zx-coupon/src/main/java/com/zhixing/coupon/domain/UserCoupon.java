package com.zhixing.coupon.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 用户券。模板信息做快照，避免模板改价后历史券语义漂移。
 * (user_id, template_id) 唯一，是「同一张券只能领一次」的最后一道防线。
 */
@Getter
@Setter
@Entity
@Table(name = "user_coupon", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "template_id"}))
public class UserCoupon {

    public static final String UNUSED = "UNUSED";
    public static final String USED = "USED";
    public static final String EXPIRED = "EXPIRED";

    /**
     * 主键由应用侧生成（毫秒时间戳 + 序列），因为领取是「先内存扣减、后异步落库」，
     * 接口必须立刻返回可用的券 ID。多实例部署时换成雪花算法即可。
     */
    @Id
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "template_id", nullable = false)
    private long templateId;

    @Column(nullable = false, length = 64)
    private String title;

    @Column(nullable = false, length = 16)
    private String type;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal threshold = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discount = BigDecimal.ZERO;

    @Column(nullable = false, length = 16)
    private String status = UNUSED;

    @Column(name = "receive_time", nullable = false)
    private LocalDateTime receiveTime = LocalDateTime.now();

    @Column(name = "expire_time", nullable = false)
    private LocalDateTime expireTime = LocalDateTime.now().plusDays(30);

    @Column(name = "use_time")
    private LocalDateTime useTime;

    public boolean usable(LocalDateTime now) {
        return UNUSED.equals(status) && !now.isAfter(expireTime);
    }
}