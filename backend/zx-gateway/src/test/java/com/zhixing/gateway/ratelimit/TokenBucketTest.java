package com.zhixing.gateway.ratelimit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenBucketTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void allowsBurstUntilCapacity() {
        TokenBucket bucket = new TokenBucket(3, 1.0, 0L);
        assertTrue(bucket.tryAcquire(0));
        assertTrue(bucket.tryAcquire(0));
        assertTrue(bucket.tryAcquire(0));
        assertFalse(bucket.tryAcquire(0), "超过突发容量必须拒绝");
    }

    @Test
    void refillsByRate() {
        TokenBucket bucket = new TokenBucket(2, 1.0, 0L);
        assertTrue(bucket.tryAcquire(0));
        assertTrue(bucket.tryAcquire(0));
        assertFalse(bucket.tryAcquire(0));
        // 1 秒后补 1 个令牌
        assertTrue(bucket.tryAcquire(SECOND));
        assertFalse(bucket.tryAcquire(SECOND));
        // 再等 5 秒，最多补到容量 2
        assertTrue(bucket.tryAcquire(6 * SECOND));
        assertTrue(bucket.tryAcquire(6 * SECOND));
        assertFalse(bucket.tryAcquire(6 * SECOND));
    }

    @Test
    void becomesIdleAfterQuietPeriod() {
        TokenBucket bucket = new TokenBucket(1, 1.0, 0L);
        assertTrue(bucket.tryAcquire(0));
        assertFalse(bucket.isIdle(SECOND, 10 * SECOND));
        assertTrue(bucket.isIdle(11 * SECOND, 10 * SECOND));
    }
}