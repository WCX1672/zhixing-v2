package com.zhixing.coupon.service;

/**
 * 券库存闸门。领取时先在这里原子扣减，扣减成功才继续落库。
 * <p>
 * 单机内存实现（{@link InMemoryCouponStockCache}）足以演示高并发下的超卖防护；
 * 多实例部署时把实现换成 Redis + Lua（HGET/HDECR 原子脚本）即可，上层无需改动。
 */
public interface CouponStockCache {

    /** 原子扣减一张，返回 false 表示已领完。 */
    boolean tryDeduct(long templateId);

    /** 回补一张（落库失败时调用）。 */
    void restore(long templateId);

    /** 剩余数量，用于列表展示。 */
    int remaining(long templateId);

    /** 用数据库里的真实库存重置缓存（服务启动预热、管理端改库存后调用）。 */
    void reset(long templateId, int stock);
}