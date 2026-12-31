package com.example.javalab.wheel.ratelimit;

/**
 * 令牌桶：以固定速率往桶里放令牌，桶容量决定可承受的突发量。
 * 请求取走一个令牌则放行，取不到则拒绝。
 */
public class TokenBucket {

    private final double capacity;
    private final double ratePerMs;
    private double tokens;
    private long lastRefillAt;

    public TokenBucket(int capacity, int ratePerSecond, long startMs) {
        this.capacity = capacity;
        this.ratePerMs = ratePerSecond / 1000.0;
        this.tokens = capacity;
        this.lastRefillAt = startMs;
    }

    public boolean tryAcquire(long nowMs) {
        refill(nowMs);
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return true;
        }
        return false;
    }

    /** 当前令牌数（保留两位小数），用于前端画曲线 */
    public double state(long nowMs) {
        refill(nowMs);
        return Math.round(tokens * 100.0) / 100.0;
    }

    private void refill(long nowMs) {
        long delta = nowMs - lastRefillAt;
        if (delta > 0) {
            tokens = Math.min(capacity, tokens + delta * ratePerMs);
            lastRefillAt = nowMs;
        }
    }
}
