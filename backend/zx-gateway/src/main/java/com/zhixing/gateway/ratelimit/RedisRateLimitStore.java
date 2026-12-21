package com.zhixing.gateway.ratelimit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Redis 令牌桶：Lua 内完成「取令牌 + 回填时间戳」，网关多实例共享同一份配额。
 * <p>
 * 用 Hash 存 tokens/ts，读写放进同一个脚本，避免并发下的竞态（Lua 在 Redis 内单线程执行）。
 */
@Component
@ConditionalOnProperty(prefix = "zx.gateway.rate-limit", name = "backend", havingValue = "redis")
public class RedisRateLimitStore implements RateLimitStore {

    private static final RedisScript<Long> TOKEN_BUCKET_SCRIPT = new DefaultRedisScript<>("""
            local tokens = redis.call('HGET', KEYS[1], 'tokens')
            local ts = redis.call('HGET', KEYS[1], 'ts')
            local capacity = tonumber(ARGV[1])
            local refill = tonumber(ARGV[2])
            local now = tonumber(ARGV[3])
            if tokens == false then
              tokens = capacity
              ts = now
            else
              tokens = math.min(capacity, tonumber(tokens) + (now - tonumber(ts)) / 1000.0 * refill)
            end
            local allowed = 0
            if tokens >= 1 then
              tokens = tokens - 1
              allowed = 1
            end
            redis.call('HSET', KEYS[1], 'tokens', tokens, 'ts', now)
            redis.call('PEXPIRE', KEYS[1], ARGV[4])
            return allowed
            """, Long.class);

    private final ReactiveStringRedisTemplate redis;
    private final RateLimitProperties properties;

    public RedisRateLimitStore(ReactiveStringRedisTemplate redis, RateLimitProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public Mono<Boolean> tryAcquire(String key) {
        List<String> args = List.of(
                String.valueOf(properties.capacity()),
                String.valueOf(properties.refillPerSecond()),
                String.valueOf(System.currentTimeMillis()),
                // 桶的空闲过期时间：10 分钟，够覆盖正常访问间隔，又不会长期占用内存
                "600000");
        return redis.execute(TOKEN_BUCKET_SCRIPT, List.of("zx:gateway:rate:" + key), args)
                .next()
                .map(result -> result != null && result == 1L)
                .defaultIfEmpty(false);
    }
}