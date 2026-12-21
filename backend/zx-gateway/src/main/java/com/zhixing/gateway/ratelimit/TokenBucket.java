package com.zhixing.gateway.ratelimit;

/**
 * 令牌桶：容量代表允许的突发量，refillPerSecond 代表稳态速率。
 * 时间源可注入，便于单测不依赖真实时钟。
 */
public final class TokenBucket {

    private final long capacity;
    private final double refillPerSecond;
    private double tokens;
    private long lastRefillNanos;
    private volatile long lastAccessNanos;

    public TokenBucket(long capacity, double refillPerSecond) {
        this(capacity, refillPerSecond, System.nanoTime());
    }

    TokenBucket(long capacity, double refillPerSecond, long nowNanos) {
        this.capacity = Math.max(capacity, 1);
        this.refillPerSecond = Math.max(refillPerSecond, 0.001);
        this.tokens = this.capacity;
        this.lastRefillNanos = nowNanos;
        this.lastAccessNanos = nowNanos;
    }

    public boolean tryAcquire() {
        return tryAcquire(System.nanoTime());
    }

    boolean tryAcquire(long nowNanos) {
        synchronized (this) {
            refill(nowNanos);
            lastAccessNanos = nowNanos;
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }
    }

    boolean isIdle(long nowNanos, long idleNanos) {
        return nowNanos - lastAccessNanos > idleNanos;
    }

    private void refill(long nowNanos) {
        if (nowNanos <= lastRefillNanos) {
            return;
        }
        double elapsedSeconds = (nowNanos - lastRefillNanos) / 1_000_000_000.0;
        tokens = Math.min(capacity, tokens + elapsedSeconds * refillPerSecond);
        lastRefillNanos = nowNanos;
    }
}