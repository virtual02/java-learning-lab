package com.example.javalab.wheel;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MiniArrayList 扩容规则测试：与 JDK 8 对齐（首次 add 扩到 10，之后 1.5 倍）。
 */
class MiniArrayListTest {

    @Test
    void emptyListStartsAtZeroCapacity() {
        MiniArrayList<String> list = new MiniArrayList<String>(0);
        assertEquals(0, list.size());
        assertEquals(0, list.capacity());
        assertTrue(list.getGrowEvents().isEmpty());
    }

    @Test
    void firstAddGrowsToDefaultCapacityTen() {
        MiniArrayList<Integer> list = new MiniArrayList<Integer>(0);
        list.add(1);

        assertEquals(1, list.size());
        assertEquals(10, list.capacity());
        assertEquals(1, list.getGrowEvents().size());
        assertArrayEquals(new int[]{1, 0, 10}, list.getGrowEvents().get(0));
    }

    @Test
    void growsByOnePointFiveForThirtyFourElements() {
        MiniArrayList<Integer> list = new MiniArrayList<Integer>(0);
        for (int i = 1; i <= 34; i++) {
            list.add(i);
        }

        assertEquals(34, list.size());
        assertEquals(49, list.capacity());

        List<int[]> events = list.getGrowEvents();
        assertEquals(5, events.size());
        assertArrayEquals(new int[]{1, 0, 10}, events.get(0));
        assertArrayEquals(new int[]{11, 10, 15}, events.get(1));
        assertArrayEquals(new int[]{16, 15, 22}, events.get(2));
        assertArrayEquals(new int[]{23, 22, 33}, events.get(3));
        assertArrayEquals(new int[]{34, 33, 49}, events.get(4));
    }

    @Test
    void keepsElementOrderAndValuesAcrossResizes() {
        MiniArrayList<Integer> list = new MiniArrayList<Integer>(0);
        for (int i = 0; i < 100; i++) {
            assertTrue(list.add(i));
        }
        assertEquals(100, list.size());
        // 10 → 15 → 22 → 33 → 49 → 73 → 109（第 110 个元素才会再扩到 163）
        assertEquals(109, list.capacity());
        for (int i = 0; i < 100; i++) {
            assertEquals(Integer.valueOf(i), list.get(i), "扩容后第 " + i + " 个元素应保持不变");
        }
    }

    @Test
    void explicitCapacityAvoidsGrowthUntilFull() {
        MiniArrayList<String> list = new MiniArrayList<String>(20);
        for (int i = 0; i < 20; i++) {
            list.add("x" + i);
        }
        assertEquals(20, list.capacity());
        assertTrue(list.getGrowEvents().isEmpty(), "容量 20 放 20 个元素不应扩容");

        list.add("overflow");
        assertEquals(30, list.capacity(), "20 的 1.5 倍是 30");
        assertEquals(1, list.getGrowEvents().size());
        assertArrayEquals(new int[]{21, 20, 30}, list.getGrowEvents().get(0));
    }

    @Test
    void negativeCapacityTreatedAsZero() {
        MiniArrayList<Integer> list = new MiniArrayList<Integer>(-5);
        assertEquals(0, list.capacity());
        list.add(7);
        assertEquals(10, list.capacity());
        assertEquals(Integer.valueOf(7), list.get(0));
    }
}
