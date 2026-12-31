package com.example.javalab.wheel.cache;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * 内存版缓存，模拟 Redis 的 GET / SET key value PX ttl 语义：
 * - TTL 采用惰性过期：读取时发现过期则删除并按未命中处理
 * - 统计命中 / 未命中次数
 * - 允许缓存空值（内部用 NULL 哨兵表示，对应“缓存空对象”防穿透）
 * - 时钟可注入，演示雪崩时用虚拟时间推进
 */
public class MiniCache {

    public static final Object NULL = new Object() {
        @Override
        public String toString() {
            return "<NULL 空值占位>";
        }
    };

    public static final class Lookup {
        public static final Lookup MISS = new Lookup(false, null);

        public final boolean hit;
        public final Object value;

        Lookup(boolean hit, Object value) {
            this.hit = hit;
            this.value = value;
        }
    }

    private static final class Entry {
        final Object value;
        final long expireAt;

        Entry(Object value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }

    private final ConcurrentHashMap<String, Entry> store = new ConcurrentHashMap<String, Entry>();
    private final LongSupplier clock;
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public MiniCache(LongSupplier clock) {
        this.clock = clock;
    }

    public Lookup get(String key) {
        Entry e = store.get(key);
        if (e == null) {
            misses.incrementAndGet();
            return Lookup.MISS;
        }
        if (clock.getAsLong() >= e.expireAt) {
            store.remove(key, e);
            misses.incrementAndGet();
            return Lookup.MISS;
        }
        hits.incrementAndGet();
        return new Lookup(true, e.value == NULL ? null : e.value);
    }

    public void put(String key, Object value, long ttlMs) {
        store.put(key, new Entry(value == null ? NULL : value, clock.getAsLong() + ttlMs));
    }

    public void remove(String key) {
        store.remove(key);
    }

    public int size() {
        int n = 0;
        for (String key : store.keySet()) {
            Entry e = store.get(key);
            if (e != null && clock.getAsLong() < e.expireAt) {
                n++;
            }
        }
        return n;
    }

    public long hits() {
        return hits.get();
    }

    public long misses() {
        return misses.get();
    }

    public void resetStats() {
        hits.set(0);
        misses.set(0);
    }
}
