package com.example.javalab.wheel.ratelimit;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 滑动窗口日志：记录窗口内每次放行请求的时间戳，统计最近 windowMs 内的数量。
 */
public class SlidingWindowLimiter {

    private final int limit;
    private final long windowMs;
    private final Deque<Long> accepted = new ArrayDeque<Long>();

    public SlidingWindowLimiter(int limit, long windowMs) {
        this.limit = limit;
        this.windowMs = windowMs;
    }

    public boolean tryAcquire(long nowMs) {
        evict(nowMs);
        if (accepted.size() < limit) {
            accepted.addLast(nowMs);
            return true;
        }
        return false;
    }

    public int state(long nowMs) {
        evict(nowMs);
        return accepted.size();
    }

    private void evict(long nowMs) {
        while (!accepted.isEmpty() && accepted.peekFirst() <= nowMs - windowMs) {
            accepted.pollFirst();
        }
    }
}
