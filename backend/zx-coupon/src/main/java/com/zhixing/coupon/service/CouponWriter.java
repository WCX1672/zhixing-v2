package com.zhixing.coupon.service;

import com.zhixing.coupon.domain.UserCoupon;

import java.util.List;

/**
 * 领券落库器：领取走「内存扣库存 + 异步落库」，把高峰期的写压力从数据库挪走。
 * 落库失败会回补库存，用户侧表现为「领取失败，请重试」。
 */
public interface CouponWriter {

    void submit(UserCoupon coupon);

    /** 尚未落库的券，查询时与数据库结果合并，保证用户立刻能看到。 */
    List<UserCoupon> pendingOf(long userId);

    int pendingCount();

    /** 立刻落库某个用户的全部待写券，供「领完就用」的场景保证可查到。 */
    void flushUser(long userId);

    void flushAll();
}