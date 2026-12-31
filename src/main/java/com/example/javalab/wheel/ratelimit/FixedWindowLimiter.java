package com.example.javalab.wheel.ratelimit;

/**
 * 固定窗口计数：每个窗口（默认 1000ms）独立计数，计数达到阈值后拒绝。
 */
public class FixedWindowLimiter {

    private final int limit;
    private final long windowMs;
    private long currentWindow = -1;
    private int count;

    public FixedWindowLimiter(int limit, long windowMs) {
        this.limit = limit;
        this.windowMs = windowMs;
    }

    public boolean tryAcquire(long nowMs) {
        long w = nowMs / windowMs;
        if (w != currentWindow) {
            currentWindow = w;
            count = 0;
        }
        if (count < limit) {
            count++;
            return true;
        }
        return false;
    }

    public int state(long nowMs) {
        return (nowMs / windowMs) == currentWindow ? count : 0;
    }
}
