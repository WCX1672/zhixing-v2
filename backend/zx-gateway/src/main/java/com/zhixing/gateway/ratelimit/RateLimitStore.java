package com.zhixing.gateway.ratelimit;

import reactor.core.publisher.Mono;

/**
 * 限流存储：令牌桶放在进程内还是 Redis，由 {@code zx.gateway.rate-limit.backend} 决定。
 * <p>
 * 网关保持无状态，多实例部署时相同 IP 的请求会落到不同实例，只有 Redis 才能共享配额。
 */
public interface RateLimitStore {

    /** 尝试取一个令牌，true 表示放行。 */
    Mono<Boolean> tryAcquire(String key);
}