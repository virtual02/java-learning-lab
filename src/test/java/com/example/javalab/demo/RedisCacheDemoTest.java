package com.example.javalab.demo;

import com.example.javalab.wheel.cache.MiniBloomFilter;
import com.example.javalab.wheel.cache.MiniCache;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 缓存演示测试：TTL、空值缓存、布隆过滤器，以及穿透 / 击穿 / 雪崩三种场景的回源次数。
 */
class RedisCacheDemoTest {

    @Test
    void miniCacheExpiresWithInjectedClock() {
        final long[] now = {0L};
        MiniCache cache = new MiniCache(() -> now[0]);
        cache.put("k", "v", 1000);
        MiniCache.Lookup hit = cache.get("k");
        assertTrue(hit.hit);
        assertEquals("v", hit.value);
        now[0] = 1000L;
        assertFalse(cache.get("k").hit, "到达 TTL 后应过期并按未命中处理");
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    void miniCacheCanCacheNullValue() {
        MiniCache cache = new MiniCache(System::currentTimeMillis);
        cache.put("missing", null, 60_000);
        MiniCache.Lookup l = cache.get("missing");
        assertTrue(l.hit, "缓存了空值后应命中，避免再次回源");
        assertNull(l.value);
    }

    @Test
    void bloomFilterHasNoFalseNegative() {
        MiniBloomFilter bloom = new MiniBloomFilter(1000, 0.01);
        for (int i = 0; i < 50; i++) {
            bloom.add("product:" + i);
        }
        for (int i = 0; i < 50; i++) {
            assertTrue(bloom.mightContain("product:" + i), "已添加的元素一定被判断为可能存在");
        }
        int falsePositive = 0;
        for (int i = 0; i < 100; i++) {
            if (bloom.mightContain("product:missing-" + i)) {
                falsePositive++;
            }
        }
        assertTrue(falsePositive <= 5, "误判率应很低，实际误判 " + falsePositive);
    }

    @Test
    @SuppressWarnings("unchecked")
    void penetrationScenarioReducesDbLoads() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("scenario", "penetration");
        req.put("requests", 60);
        Map<String, Object> res = new RedisCacheDemoController().run(req);
        List<Map<String, Object>> modes = (List<Map<String, Object>>) res.get("modes");

        assertEquals(60L, ((Number) modes.get(0).get("dbLoads")).longValue(), "无防护时每次请求都回源");
        assertEquals(1L, ((Number) modes.get(1).get("dbLoads")).longValue(), "缓存空值后只回源一次");
        assertEquals(0L, ((Number) modes.get(2).get("dbLoads")).longValue(), "布隆过滤器直接拦截");
    }

    @Test
    @SuppressWarnings("unchecked")
    void breakdownScenarioOnlyOneRebuild() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("scenario", "breakdown");
        req.put("concurrency", 30);
        Map<String, Object> res = new RedisCacheDemoController().run(req);
        List<Map<String, Object>> modes = (List<Map<String, Object>>) res.get("modes");

        assertEquals(30L, ((Number) modes.get(0).get("dbLoads")).longValue(), "无防护时 30 个并发全部回源");
        assertEquals(1L, ((Number) modes.get(1).get("dbLoads")).longValue(), "互斥重建只查库一次");
        assertEquals(1L, ((Number) modes.get(2).get("dbLoads")).longValue(), "逻辑过期只让一个线程重建");
    }

    @Test
    @SuppressWarnings("unchecked")
    void avalancheScenarioJitterSpreadsExpiry() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("scenario", "avalanche");
        Map<String, Object> res = new RedisCacheDemoController().run(req);
        List<Map<String, Object>> modes = (List<Map<String, Object>>) res.get("modes");

        long uniform = ((Number) modes.get(0).get("dbLoads")).longValue();
        long jitter = ((Number) modes.get(1).get("dbLoads")).longValue();
        assertEquals(50L, uniform, "统一 TTL 全部过期，50 个 key 全部回源");
        assertTrue(jitter > 0 && jitter < 50, "随机抖动后同一时刻只有部分 key 过期，实际 " + jitter);
    }
}
