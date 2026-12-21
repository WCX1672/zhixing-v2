package com.zhixing.coupon.service;

import com.zhixing.coupon.domain.CouponTemplate;
import com.zhixing.coupon.repo.CouponTemplateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 进程内库存闸门：ConcurrentHashMap + AtomicInteger 原子扣减，保证单机不超卖。
 * <p>
 * 首次使用某个模板时按需从库里加载真实库存；服务重启后缓存自动归零重载，
 * 不会出现「缓存库存大于真实库存」的漂移（重启期间未落库的领取会按失败回补）。
 */
@Component
@Profile("!docker")
public class InMemoryCouponStockCache implements CouponStockCache {

    private static final Logger log = LoggerFactory.getLogger(InMemoryCouponStockCache.class);

    private final CouponTemplateRepository templateRepository;
    private final Map<Long, AtomicInteger> stocks = new ConcurrentHashMap<>();

    public InMemoryCouponStockCache(CouponTemplateRepository templateRepository) {
        this.templateRepository = templateRepository;
    }

    @Override
    public boolean tryDeduct(long templateId) {
        AtomicInteger stock = stockOf(templateId);
        while (true) {
            int current = stock.get();
            if (current <= 0) {
                return false;
            }
            if (stock.compareAndSet(current, current - 1)) {
                return true;
            }
        }
    }

    @Override
    public void restore(long templateId) {
        stockOf(templateId).incrementAndGet();
    }

    @Override
    public int remaining(long templateId) {
        return Math.max(stockOf(templateId).get(), 0);
    }

    @Override
    public void reset(long templateId, int stock) {
        stocks.put(templateId, new AtomicInteger(Math.max(stock, 0)));
    }

    private AtomicInteger stockOf(long templateId) {
        return stocks.computeIfAbsent(templateId, id -> {
            int stock = templateRepository.findById(id)
                    .map(CouponTemplate::getStock)
                    .orElse(0);
            log.info("加载券库存 template={} stock={}", id, stock);
            return new AtomicInteger(Math.max(stock, 0));
        });
    }
}