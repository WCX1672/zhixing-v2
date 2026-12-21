package com.zhixing.coupon.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.common.exception.BizException;
import com.zhixing.coupon.domain.UserCoupon;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redis 版领券落库器：待写券放 Hash（member 为 {@code userId:couponId}），
 * 到期时间放 ZSet，后台线程按到期时间逐条弹出落库。
 * <p>
 * 与进程内 DelayQueue 的语义一致，但待写券对所有实例可见：
 * 用户在 A 实例领券、请求落到 B 实例也能查到；实例重启也不会丢窗口内的券。
 * 弹出与删除在同一个 Lua 脚本里完成，多个实例不会重复处理同一条。
 */
@Component
@Profile("docker")
public class RedisCouponWriter implements CouponWriter {

    private static final Logger log = LoggerFactory.getLogger(RedisCouponWriter.class);

    private static final String PENDING_HASH = "zx:coupon:pending";
    private static final String PENDING_DUE = "zx:coupon:pending:due";

    private static final RedisScript<String> POP_DUE_SCRIPT = new DefaultRedisScript<>("""
            local members = redis.call('ZRANGEBYSCORE', KEYS[2], '-inf', ARGV[1], 'LIMIT', 0, 1)
            if #members == 0 then
              return nil
            end
            local member = members[1]
            local value = redis.call('HGET', KEYS[1], member)
            redis.call('ZREM', KEYS[2], member)
            redis.call('HDEL', KEYS[1], member)
            return value
            """, String.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final CouponReceivePersister persister;
    private final CouponStockCache stockCache;
    private final long flushDelayMillis;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "coupon-writer");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean running = new AtomicBoolean(true);

    public RedisCouponWriter(StringRedisTemplate redis, ObjectMapper objectMapper,
                             CouponReceivePersister persister, CouponStockCache stockCache,
                             @Value("${zx.coupon.flush-delay-ms:300}") long flushDelayMillis) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.persister = persister;
        this.stockCache = stockCache;
        this.flushDelayMillis = Math.max(flushDelayMillis, 0);
    }

    @PostConstruct
    void start() {
        worker.execute(this::loop);
    }

    @PreDestroy
    void stop() {
        running.set(false);
        worker.shutdownNow();
        flushAll();
    }

    @Override
    public void submit(UserCoupon coupon) {
        String member = member(coupon.getUserId(), coupon.getId());
        try {
            redis.opsForHash().put(PENDING_HASH, member, objectMapper.writeValueAsString(coupon));
            redis.opsForZSet().add(PENDING_DUE, member, System.currentTimeMillis() + flushDelayMillis);
        } catch (Exception ex) {
            // 序列化/网络异常：直接把这次领取当作失败，回补库存，避免「扣了库存没券」
            stockCache.restore(coupon.getTemplateId());
            throw BizException.internal("领券失败，请稍后重试");
        }
    }

    @Override
    public List<UserCoupon> pendingOf(long userId) {
        List<UserCoupon> result = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : redis.opsForHash().entries(PENDING_HASH).entrySet()) {
            if (!String.valueOf(entry.getKey()).startsWith(userId + ":")) {
                continue;
            }
            UserCoupon coupon = parse(String.valueOf(entry.getValue()));
            if (coupon != null) {
                result.add(coupon);
            }
        }
        return result;
    }

    @Override
    public int pendingCount() {
        Long size = redis.opsForZSet().zCard(PENDING_DUE);
        return size == null ? 0 : size.intValue();
    }

    @Override
    public void flushUser(long userId) {
        for (Map.Entry<Object, Object> entry : redis.opsForHash().entries(PENDING_HASH).entrySet()) {
            String member = String.valueOf(entry.getKey());
            if (!member.startsWith(userId + ":")) {
                continue;
            }
            redis.opsForZSet().remove(PENDING_DUE, member);
            redis.opsForHash().delete(PENDING_HASH, member);
            flushValue(String.valueOf(entry.getValue()));
        }
    }

    @Override
    public void flushAll() {
        for (Map.Entry<Object, Object> entry : redis.opsForHash().entries(PENDING_HASH).entrySet()) {
            String member = String.valueOf(entry.getKey());
            redis.opsForZSet().remove(PENDING_DUE, member);
            redis.opsForHash().delete(PENDING_HASH, member);
            flushValue(String.valueOf(entry.getValue()));
        }
    }

    private void loop() {
        while (running.get()) {
            try {
                String value = redis.execute(POP_DUE_SCRIPT, List.of(PENDING_HASH, PENDING_DUE),
                        String.valueOf(System.currentTimeMillis()));
                if (value == null) {
                    Thread.sleep(200);
                    continue;
                }
                flushValue(value);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("领券落库异常: {}", ex.getMessage());
                sleepQuietly();
            }
        }
    }

    private void flushValue(String value) {
        UserCoupon coupon = parse(value);
        if (coupon == null) {
            return;
        }
        try {
            persister.persist(coupon);
        } catch (DataIntegrityViolationException ex) {
            log.info("重复领取，忽略并回补库存 template={} user={}", coupon.getTemplateId(), coupon.getUserId());
            stockCache.restore(coupon.getTemplateId());
        } catch (Exception ex) {
            log.warn("领券落库失败，回补库存 template={} user={}: {}",
                    coupon.getTemplateId(), coupon.getUserId(), ex.getMessage());
            stockCache.restore(coupon.getTemplateId());
        }
    }

    private UserCoupon parse(String json) {
        try {
            return objectMapper.readValue(json, UserCoupon.class);
        } catch (Exception ex) {
            log.warn("待写券反序列化失败，已忽略: {}", ex.getMessage());
            return null;
        }
    }

    private static void sleepQuietly() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static String member(long userId, long couponId) {
        return userId + ":" + couponId;
    }
}