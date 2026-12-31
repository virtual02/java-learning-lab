package com.example.javalab.wheel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 手写的 ArrayList 简化版：只保留 add 与扩容逻辑，并记录每次扩容，便于可视化。
 * 规则对齐 JDK 8：空列表首次 add 扩到 10，之后每次 1.5 倍（old + old >> 1）。
 */
public class MiniArrayList<E> {

    private Object[] data;
    private int size;
    /** 每次扩容记录：[触发扩容时的 size, 扩容前容量, 扩容后容量] */
    private final List<int[]> growEvents = new ArrayList<int[]>();

    public MiniArrayList(int initialCapacity) {
        this.data = new Object[Math.max(0, initialCapacity)];
    }

    public boolean add(E e) {
        if (size + 1 > data.length) {
            grow(size + 1);
        }
        data[size++] = e;
        return true;
    }

    private void grow(int minCapacity) {
        int old = data.length;
        int nw;
        if (old == 0) {
            nw = Math.max(10, minCapacity);
        } else {
            nw = old + (old >> 1);
            if (nw < minCapacity) {
                nw = minCapacity;
            }
        }
        data = Arrays.copyOf(data, nw);
        growEvents.add(new int[]{size + 1, old, nw});
    }

    public int size() {
        return size;
    }

    public int capacity() {
        return data.length;
    }

    public E get(int index) {
        @SuppressWarnings("unchecked")
        E e = (E) data[index];
        return e;
    }

    public List<int[]> getGrowEvents() {
        return growEvents;
    }
}
