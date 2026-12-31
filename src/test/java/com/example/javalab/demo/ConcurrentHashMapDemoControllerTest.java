package com.example.javalab.demo;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ConcurrentHashMap 演示测试：线程安全实现必须精确，CHM 上的 get+put 复合操作会丢更新。
 */
class ConcurrentHashMapDemoControllerTest {

    @Test
    @SuppressWarnings("unchecked")
    void concurrentPutAndMergeAreExactButGetThenPutLosesUpdates() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("threads", 8);
        req.put("perThread", 2000);
        Map<String, Object> res = new ConcurrentHashMapDemoController().run(req);

        long expected = 16000L;
        assertEquals(expected, ((Number) res.get("expected")).longValue());
        List<Map<String, Object>> modes = (List<Map<String, Object>>) res.get("modes");
        assertEquals(5, modes.size());

        Map<String, Object> chmPut = modes.get(2);
        assertTrue((Boolean) chmPut.get("exact"), "ConcurrentHashMap 并发 put 结果应精确");
        assertEquals(expected, ((Number) chmPut.get("actual")).longValue());

        Map<String, Object> getThenPut = modes.get(3);
        assertFalse((Boolean) getThenPut.get("exact"), "CHM 上 get + put 是复合操作，并发下应丢失更新");
        assertTrue(((Number) getThenPut.get("lost")).longValue() > 0);

        Map<String, Object> merge = modes.get(4);
        assertTrue((Boolean) merge.get("exact"), "merge 是原子复合方法，结果应精确");
        assertEquals(expected, ((Number) merge.get("actual")).longValue());
    }
}
