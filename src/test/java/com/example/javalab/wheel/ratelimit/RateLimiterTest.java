package com.example.javalab.wheel.ratelimit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 三种限流算法的确定性（可控时间）单元测试。
 */
class RateLimiterTest {

    // ---------- 令牌桶 ----------

    @Test
    void tokenBucketAllowsBurstUpToCapacityThenRejects() {
        TokenBucket bucket = new TokenBucket(5, 10, 0L); // 容量 5，每秒补 10 个，即每 100ms 1 个
        assertEquals(5.0, bucket.state(0L), 0.0001);

        for (int i = 0; i < 5; i++) {
            assertTrue(bucket.tryAcquire(0L), "初始 5 个令牌应全部放行，第 " + (i + 1) + " 次");
        }
        assertFalse(bucket.tryAcquire(0L), "令牌用完后应立即拒绝");
        assertEquals(0.0, bucket.state(0L), 0.0001);
    }

    @Test
    void tokenBucketRefillsAtFixedRateAndCapsAtCapacity() {
        TokenBucket bucket = new TokenBucket(5, 10, 0L); // 1 个令牌 / 100ms
        for (int i = 0; i < 5; i++) {
            assertTrue(bucket.tryAcquire(0L));
        }
        assertFalse(bucket.tryAcquire(50L), "50ms 只补 0.5 个令牌，不足 1 个应拒绝");
        assertEquals(0.5, bucket.state(50L), 0.0001);

        assertTrue(bucket.tryAcquire(100L), "到 100ms 补满 1 个令牌，可以放行");
        assertFalse(bucket.tryAcquire(100L));

        assertEquals(5.0, bucket.state(60_000L), 0.0001, "长时间空闲后令牌数不超过桶容量");
        for (int i = 0; i < 5; i++) {
            assertTrue(bucket.tryAcquire(60_000L));
        }
        assertFalse(bucket.tryAcquire(60_000L));
    }

    @Test
    void tokenBucketRejectedRequestDoesNotConsumeTokens() {
        TokenBucket bucket = new TokenBucket(1, 10, 0L);
        assertTrue(bucket.tryAcquire(0L));
        assertFalse(bucket.tryAcquire(10L));
        assertEquals(0.1, bucket.state(10L), 0.0001);
        assertFalse(bucket.tryAcquire(50L));        // 0.4 → 0.5? 不，50ms 时累计 0.5
        assertTrue(bucket.tryAcquire(100L), "累计到 1 个令牌后放行");
    }

    // ---------- 滑动窗口日志 ----------

    @Test
    void slidingWindowCountsOnlyRequestsInsideWindow() {
        SlidingWindowLimiter limiter = new SlidingWindowLimiter(3, 1000L);
        assertTrue(limiter.tryAcquire(0L));
        assertTrue(limiter.tryAcquire(100L));
        assertTrue(limiter.tryAcquire(200L));
        assertFalse(limiter.tryAcquire(300L), "最近 1 秒已有 3 次，第 4 次应拒绝");
        assertEquals(3, limiter.state(300L));

        assertTrue(limiter.tryAcquire(1000L), "t=0 的记录滑出窗口后可以再放行一次");
        assertFalse(limiter.tryAcquire(1001L), "此时窗口内为 100、200、1000 共 3 次");
        assertEquals(3, limiter.state(1001L));
    }

    @Test
    void slidingWindowEvictsExactlyAtBoundary() {
        SlidingWindowLimiter limiter = new SlidingWindowLimiter(1, 1000L);
        assertTrue(limiter.tryAcquire(500L));
        assertFalse(limiter.tryAcquire(1499L), "未满 1000ms 不能再次放行");
        assertTrue(limiter.tryAcquire(1500L), "恰好满 1000ms 时旧记录过期");
    }

    // ---------- 固定窗口 ----------

    @Test
    void fixedWindowAllowsDoubleBurstAcrossBoundary() {
        FixedWindowLimiter limiter = new FixedWindowLimiter(10, 1000L);
        int accepted = 0;
        // 第一秒最后 100ms 打满 10 个
        for (int i = 0; i < 10; i++) {
            if (limiter.tryAcquire(900L)) {
                accepted++;
            }
        }
        assertFalse(limiter.tryAcquire(999L));
        // 跨过 1000ms 进入新窗口，再打满 10 个
        for (int i = 0; i < 10; i++) {
            if (limiter.tryAcquire(1000L)) {
                accepted++;
            }
        }
        assertEquals(20, accepted, "在 900~1000ms 这 100ms 区间内，固定窗口放行了 2 倍阈值的请求");
        assertFalse(limiter.tryAcquire(1000L));
    }

    @Test
    void fixedWindowResetsWhenWindowChanges() {
        FixedWindowLimiter limiter = new FixedWindowLimiter(2, 1000L);
        assertTrue(limiter.tryAcquire(0L));
        assertTrue(limiter.tryAcquire(500L));
        assertFalse(limiter.tryAcquire(999L));
        assertEquals(2, limiter.state(999L));
        assertEquals(0, limiter.state(1000L), "新窗口的状态应清零");
        assertTrue(limiter.tryAcquire(1000L));
        assertTrue(limiter.tryAcquire(1500L));
        assertFalse(limiter.tryAcquire(1699L));
    }
}
