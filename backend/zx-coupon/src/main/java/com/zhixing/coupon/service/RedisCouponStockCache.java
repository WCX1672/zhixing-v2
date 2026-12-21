package com.zhixing.coupon.service;

import com.zhixing.coupon.domain.CouponTemplate;
import com.zhixing.coupon.repo.CouponTemplateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Redis 库存闸门：用 Lua 在 Redis 内完成「判断余量 + 扣减」，多实例部署也不会超卖。
 * <p>
 * 首次访问某个模板时按需从库里初始化（SETNX，避免并发下互相覆盖），
 * 先扣后判的写法省掉一次读请求；返回 -1 表示 key 不存在，回源初始化后重试一次。
 */
@Component
@Profile("docker")
public class RedisCouponStockCache implements CouponStockCache {

    private static final Logger log = LoggerFactory.getLogger(RedisCouponStockCache.class);

    private static final RedisScript<Long> DEDUCT_SCRIPT = new DefaultRedisScript<>("""
            local stock = redis.call('GET', KEYS[1])
            if stock == false then
              return -1
            end
            if tonumber(stock) <= 0 then
              return 0
            end
            redis.call('DECR', KEYS[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final CouponTemplateRepository templateRepository;

    public RedisCouponStockCache(StringRedisTemplate redis, CouponTemplateRepository templateRepository) {
        this.redis = redis;
        this.templateRepository = templateRepository;
    }

    @Override
    public boolean tryDeduct(long templateId) {
        Long result = redis.execute(DEDUCT_SCRIPT, List.of(key(templateId)));
        if (result != null && result == -1L) {
            ensureStock(templateId);
            result = redis.execute(DEDUCT_SCRIPT, List.of(key(templateId)));
        }
        return result != null && result == 1L;
    }

    @Override
    public void restore(long templateId) {
        redis.opsForValue().increment(key(templateId));
    }

    @Override
    public int remaining(long templateId) {
        String value = redis.opsForValue().get(key(templateId));
        if (value == null) {
            ensureStock(templateId);
            value = redis.opsForValue().get(key(templateId));
        }
        return value == null ? 0 : Math.max(Integer.parseInt(value), 0);
    }

    @Override
    public void reset(long templateId, int stock) {
        redis.opsForValue().set(key(templateId), String.valueOf(Math.max(stock, 0)));
    }

    /** 从数据库初始化库存；SETNX 保证多实例同时首次访问时只有一个生效。 */
    private void ensureStock(long templateId) {
        int stock = templateRepository.findById(templateId)
                .map(CouponTemplate::getStock)
                .orElse(0);
        Boolean created = redis.opsForValue().setIfAbsent(key(templateId), String.valueOf(Math.max(stock, 0)));
        if (Boolean.TRUE.equals(created)) {
            log.info("初始化券库存 template={} stock={}", templateId, stock);
        }
    }

    private static String key(long templateId) {
        return "zx:coupon:stock:" + templateId;
    }
}