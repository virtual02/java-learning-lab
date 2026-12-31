package com.example.javalab.wheel.cache;

import java.util.BitSet;

/**
 * 布隆过滤器：位数组 + k 个哈希函数。
 * - 添加：把 k 个位置置 1
 * - 查询：只要有一位是 0 则一定不存在；全是 1 则可能存在（有误判率）
 * 标准实现不支持删除。
 */
public class MiniBloomFilter {

    private final BitSet bits;
    private final int bitSize;
    private final int hashCount;

    public MiniBloomFilter(int expectedElements, double fpp) {
        int m = (int) Math.ceil(-expectedElements * Math.log(fpp) / (Math.log(2) * Math.log(2)));
        this.bitSize = Math.max(64, m);
        this.hashCount = Math.max(1, (int) Math.round((double) bitSize / expectedElements * Math.log(2)));
        this.bits = new BitSet(bitSize);
    }

    public void add(String key) {
        for (int i = 0; i < hashCount; i++) {
            bits.set(index(key, i));
        }
    }

    public boolean mightContain(String key) {
        for (int i = 0; i < hashCount; i++) {
            if (!bits.get(index(key, i))) {
                return false;
            }
        }
        return true;
    }

    public int getBitSize() {
        return bitSize;
    }

    public int getHashCount() {
        return hashCount;
    }

    private int index(String key, int seed) {
        int h = key.hashCode() ^ (seed * 0x9e3779b9);
        h ^= (h >>> 16);
        h *= 0x85ebca6b;
        h ^= (h >>> 13);
        return Math.floorMod(h, bitSize);
    }
}
