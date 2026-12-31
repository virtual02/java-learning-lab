package com.example.javalab.wheel;

import java.util.ArrayList;
import java.util.List;

/**
 * 手写 HashMap（JDK 8 思路简化版）：数组 + 链表，扰动函数、0.75 负载因子、2 倍扩容。
 * 每次 put 的中间状态都会记录成 Step，前端据此逐帧回放。
 */
public class MiniHashMap {

    private static class Node {
        final String key;
        String value;
        final int hash;
        Node next;

        Node(String key, String value, int hash) {
            this.key = key;
            this.value = value;
            this.hash = hash;
        }
    }

    /** 扩容时某个节点从旧桶移动到新桶 */
    public static class Move {
        public String key;
        public int from;
        public int to;

        public Move(String key, int from, int to) {
            this.key = key;
            this.from = from;
            this.to = to;
        }
    }

    /** 一步 put 的完整快照 */
    public static class Step {
        public String action;
        public String message;
        public String key;
        public String value;
        public int hashRaw;
        public int hash;
        public int index = -1;
        public int capacity;
        public int size;
        public List<Move> rehash;
        public List<List<String[]>> table;
    }

    private Node[] table;
    private int size;
    private final List<Step> steps = new ArrayList<Step>();

    public MiniHashMap(int initialCapacity) {
        int cap = Math.max(1, initialCapacity);
        int n = 1;
        while (n < cap) {
            n <<= 1;
        }
        this.table = new Node[n];
    }

    private int threshold() {
        return (int) (table.length * 0.75f);
    }

    private static int spread(int h) {
        return h ^ (h >>> 16);
    }

    public void put(String key, String value) {
        int hashRaw = key.hashCode();
        int hash = spread(hashRaw);

        // JDK 8：先插入再判断 size > threshold；这里为了演示清晰，先扩容再插入
        if (size + 1 > threshold()) {
            resize();
        }

        int n = table.length;
        int index = (n - 1) & hash;
        Node e = table[index];
        int chainLen = 0;
        while (e != null) {
            chainLen++;
            if (e.hash == hash && (e.key == key || e.key.equals(key))) {
                e.value = value;
                record("UPDATE", key, value, hashRaw, hash, index, null,
                        "桶 " + index + " 中遍历链表，找到相同 key，覆盖 value（链表长度 " + chainLen + "）");
                return;
            }
            e = e.next;
        }

        Node node = new Node(key, value, hash);
        if (table[index] == null) {
            table[index] = node;
        } else {
            Node tail = table[index];
            while (tail.next != null) {
                tail = tail.next;
            }
            tail.next = node;
        }
        size++;
        record("INSERT", key, value, hashRaw, hash, index, null,
                table[index] == node
                        ? "桶 " + index + " 为空，直接放入新节点"
                        : "桶 " + index + " 已有节点，发生哈希冲突，追加到链尾（链表长度 " + (chainLen + 1) + "）");
    }

    private void resize() {
        Node[] oldTable = table;
        int oldCap = oldTable.length;
        int newCap = oldCap << 1;
        Node[] newTable = new Node[newCap];
        List<Move> moves = new ArrayList<Move>();

        for (int i = 0; i < oldCap; i++) {
            for (Node e = oldTable[i]; e != null; e = e.next) {
                int newIndex = (newCap - 1) & e.hash;
                moves.add(new Move(e.key, i, newIndex));
                if (newTable[newIndex] == null) {
                    newTable[newIndex] = new Node(e.key, e.value, e.hash);
                } else {
                    Node tail = newTable[newIndex];
                    while (tail.next != null) {
                        tail = tail.next;
                    }
                    tail.next = new Node(e.key, e.value, e.hash);
                }
            }
        }
        table = newTable;

        Step s = new Step();
        s.action = "RESIZE";
        s.capacity = newCap;
        s.size = size;
        s.rehash = moves;
        s.table = snapshot();
        StringBuilder sb = new StringBuilder();
        sb.append("插入前发现 size+1=").append(size + 1)
                .append(" > threshold=").append((int) (oldCap * 0.75f))
                .append("，扩容 ").append(oldCap).append(" → ").append(newCap)
                .append("，rehash ").append(size).append(" 个节点");
        if (moves.size() <= 8) {
            sb.append("：");
            for (Move m : moves) {
                sb.append(m.key).append(" ").append(m.from).append("→").append(m.to).append("  ");
            }
        }
        s.message = sb.toString();
        steps.add(s);
    }

    private void record(String action, String key, String value, int hashRaw, int hash,
                        int index, List<Move> rehash, String message) {
        Step s = new Step();
        s.action = action;
        s.key = key;
        s.value = value;
        s.hashRaw = hashRaw;
        s.hash = hash;
        s.index = index;
        s.capacity = table.length;
        s.size = size;
        s.rehash = rehash;
        s.message = message;
        s.table = snapshot();
        steps.add(s);
    }

    /** 深拷贝当前桶表为 [[ [key,value], ... ], ...] 结构，供 JSON 序列化 */
    public List<List<String[]>> snapshot() {
        List<List<String[]>> copy = new ArrayList<List<String[]>>();
        for (Node head : table) {
            List<String[]> chain = new ArrayList<String[]>();
            for (Node e = head; e != null; e = e.next) {
                chain.add(new String[]{e.key, e.value});
            }
            copy.add(chain);
        }
        return copy;
    }

    public String get(String key) {
        int hash = spread(key.hashCode());
        int index = (table.length - 1) & hash;
        for (Node e = table[index]; e != null; e = e.next) {
            if (e.hash == hash && (e.key == key || e.key.equals(key))) {
                return e.value;
            }
        }
        return null;
    }

    public int size() {
        return size;
    }

    public int capacity() {
        return table.length;
    }

    public List<Step> getSteps() {
        return steps;
    }
}
