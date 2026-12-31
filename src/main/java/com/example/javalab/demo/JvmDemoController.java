package com.example.javalab.demo;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通过 JVM 自带的 MXBean 读取真实内存数据，并提供分配 / 释放 / GC / 栈溢出 演示。
 */
@RestController
@RequestMapping("/api/demos/jvm")
public class JvmDemoController {

    private static final long MB = 1024L * 1024L;
    private static final List<byte[]> HOLD = Collections.synchronizedList(new ArrayList<byte[]>());
    private int depth;

    @GetMapping("/runtime")
    public Map<String, Object> runtime() {
        MemoryMXBean mem = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = mem.getHeapMemoryUsage();
        MemoryUsage nonHeap = mem.getNonHeapMemoryUsage();

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("heapUsedMb", heap.getUsed() / MB);
        res.put("heapCommittedMb", heap.getCommitted() / MB);
        res.put("heapMaxMb", heap.getMax() < 0 ? -1 : heap.getMax() / MB);
        res.put("nonHeapUsedMb", nonHeap.getUsed() / MB);
        res.put("threadCount", ManagementFactory.getThreadMXBean().getThreadCount());
        res.put("holdCount", HOLD.size());

        List<Map<String, Object>> pools = new ArrayList<Map<String, Object>>();
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            MemoryUsage u = pool.getUsage();
            if (u == null) {
                continue;
            }
            Map<String, Object> p = new LinkedHashMap<String, Object>();
            p.put("name", pool.getName());
            p.put("type", pool.getType() == MemoryType.HEAP ? "HEAP" : "NON_HEAP");
            p.put("usedMb", u.getUsed() / MB);
            p.put("committedMb", u.getCommitted() / MB);
            p.put("maxMb", u.getMax() < 0 ? null : u.getMax() / MB);
            pools.add(p);
        }
        res.put("pools", pools);

        List<Map<String, Object>> gcs = new ArrayList<Map<String, Object>>();
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            Map<String, Object> g = new LinkedHashMap<String, Object>();
            g.put("name", gc.getName());
            g.put("count", gc.getCollectionCount());
            g.put("timeMs", gc.getCollectionTime());
            gcs.add(g);
        }
        res.put("gcs", gcs);
        return res;
    }

    @PostMapping("/allocate")
    public Map<String, Object> allocate(@RequestBody(required = false) Map<String, Object> req) {
        int mb = DemoSupport.clamp(req == null ? null : req.get("mb"), 16, 1, 64);
        if (HOLD.size() < 12) {
            HOLD.add(new byte[mb * 1024 * 1024]);
        }
        return runtime();
    }

    @PostMapping("/free")
    public Map<String, Object> free() {
        HOLD.clear();
        return runtime();
    }

    @PostMapping("/gc")
    public Map<String, Object> gc() throws InterruptedException {
        System.gc();
        Thread.sleep(150);
        return runtime();
    }

    @PostMapping("/stackoverflow")
    public Map<String, Object> stackOverflow() {
        depth = 0;
        boolean overflow = false;
        try {
            dive();
        } catch (StackOverflowError e) {
            overflow = true;
        }
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("depth", depth);
        res.put("overflow", overflow);
        res.put("error", "java.lang.StackOverflowError");
        return res;
    }

    private void dive() {
        depth++;
        dive();
    }
}
