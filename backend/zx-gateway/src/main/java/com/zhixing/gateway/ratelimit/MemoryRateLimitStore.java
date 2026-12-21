package com.zhixing.gateway.ratelimit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 单机令牌桶：本地开发/单实例默认实现，零外部依赖。
 * 超过 10 分钟未访问的桶会被惰性清理，避免长尾 IP 把内存撑大。
 */
@Component
@ConditionalOnProperty(prefix = "zx.gateway.rate-limit", name = "backend",
        havingValue = "memory", matchIfMissing = true)
public class MemoryRateLimitStore implements RateLimitStore {

    private static final long IDLE_NANOS = 10 * 60 * 1_000_000_000L;
    private static final int CLEANUP_INTERVAL = 1024;

    private final RateLimitProperties properties;
    private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final AtomicLong counter = new AtomicLong();

    public MemoryRateLimitStore(RateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    public Mono<Boolean> tryAcquire(String key) {
        TokenBucket bucket = buckets.computeIfAbsent(key,
                ignored -> new TokenBucket(properties.capacity(), properties.refillPerSecond()));
        cleanupOnce();
        return Mono.just(bucket.tryAcquire());
    }

    private void cleanupOnce() {
        if (counter.incrementAndGet() % CLEANUP_INTERVAL != 0) {
            return;
        }
        long now = System.nanoTime();
        buckets.entrySet().removeIf(entry -> entry.getValue().isIdle(now, IDLE_NANOS));
    }
}