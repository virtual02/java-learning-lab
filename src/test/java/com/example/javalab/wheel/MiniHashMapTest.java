package com.example.javalab.wheel;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MiniHashMap 测试：容量对齐 2 的幂、扰动与冲突链、更新覆盖、扩容 rehash 正确性。
 */
class MiniHashMapTest {

    @Test
    void capacityRoundsUpToPowerOfTwo() {
        assertEquals(1, new MiniHashMap(1).capacity());
        assertEquals(2, new MiniHashMap(2).capacity());
        assertEquals(4, new MiniHashMap(3).capacity());
        assertEquals(8, new MiniHashMap(5).capacity());
        assertEquals(16, new MiniHashMap(10).capacity());
        assertEquals(16, new MiniHashMap(16).capacity());
    }

    @Test
    void putAndGetBasics() {
        MiniHashMap map = new MiniHashMap(16);
        map.put("apple", "1");
        map.put("banana", "2");

        assertEquals(2, map.size());
        assertEquals(16, map.capacity());
        assertEquals("1", map.get("apple"));
        assertEquals("2", map.get("banana"));
        assertNull(map.get("missing"));
        assertEquals(2, map.getSteps().size());
    }

    @Test
    void updatingExistingKeyDoesNotIncreaseSize() {
        MiniHashMap map = new MiniHashMap(16);
        map.put("apple", "1");
        map.put("banana", "2");
        map.put("apple", "9");

        assertEquals(2, map.size());
        assertEquals("9", map.get("apple"));
        assertEquals("2", map.get("banana"));
        assertEquals("UPDATE", map.getSteps().get(2).action);
        assertEquals(16, map.capacity(), "更新已有 key 不应触发扩容");
    }

    @Test
    void collidingKeysShareBucketAndStayDistinguishable() {
        // "Aa" 与 "BB" 的 hashCode 都是 2112，必然落到同一个桶
        assertEquals("Aa".hashCode(), "BB".hashCode());

        MiniHashMap map = new MiniHashMap(16);
        map.put("Aa", "first");
        map.put("BB", "second");

        assertEquals(2, map.size());
        assertEquals("first", map.get("Aa"));
        assertEquals("second", map.get("BB"));
        assertEquals("INSERT", map.getSteps().get(1).action);
        assertEquals(map.getSteps().get(0).index, map.getSteps().get(1).index, "两个冲突 key 应落在同一个桶");

        int maxChain = 0;
        for (List<String[]> chain : map.snapshot()) {
            maxChain = Math.max(maxChain, chain.size());
        }
        assertEquals(2, maxChain, "同一个桶里应挂成一条长度 2 的链表");
    }

    @Test
    void resizesWhenSizeExceedsThresholdAndKeepsAllEntries() {
        MiniHashMap map = new MiniHashMap(4);
        // 阈值 = 4 * 0.75 = 3：插入第 4 个前扩容到 8，第 7 个前扩到 16，第 13 个前扩到 32
        for (int i = 0; i < 20; i++) {
            map.put("k" + i, "v" + i);
        }

        assertEquals(20, map.size());
        assertEquals(32, map.capacity());
        for (int i = 0; i < 20; i++) {
            assertEquals("v" + i, map.get("k" + i), "扩容后 k" + i + " 应仍可查到");
        }

        int resizes = 0;
        for (MiniHashMap.Step step : map.getSteps()) {
            if ("RESIZE".equals(step.action)) {
                resizes++;
                int newCap = step.capacity;
                int oldCap = newCap / 2;
                assertEquals(newCap, step.table.size(), "快照桶数量应等于新容量");
                for (MiniHashMap.Move move : step.rehash) {
                    assertTrue(move.to == move.from || move.to == move.from + oldCap,
                            "节点 " + move.key + " 只能留在原下标或移动到 原下标+oldCap");
                    assertTrue(move.to >= 0 && move.to < newCap);
                }
            }
        }
        assertEquals(3, resizes, "4→8、8→16、16→32 共 3 次扩容");
    }

    @Test
    void resizeSnapshotContainsAllKeysExactlyOnce() {
        MiniHashMap map = new MiniHashMap(4);
        for (int i = 0; i < 13; i++) {
            map.put("key" + i, String.valueOf(i));
        }
        List<List<String[]>> table = map.snapshot();
        int count = 0;
        boolean[] seen = new boolean[13];
        for (List<String[]> chain : table) {
            for (String[] kv : chain) {
                int idx = Integer.parseInt(kv[0].substring(3));
                seen[idx] = true;
                count++;
                assertEquals(String.valueOf(idx), kv[1]);
            }
        }
        assertEquals(13, count);
        for (int i = 0; i < 13; i++) {
            assertTrue(seen[i], "key" + i + " 应恰好出现一次");
        }
    }

    @Test
    void nullKeyIsNotSupportedByMiniImplementation() {
        // 手写版面向演示，用 String 作为 key，不做 null 特殊处理；这里只确认常规 key 的语义
        MiniHashMap map = new MiniHashMap(8);
        map.put("", "empty");
        assertEquals("empty", map.get(""));
    }
}
