package com.example.javalab.demo;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * ConcurrentHashMap 演示：真实多线程下对比 HashMap、synchronizedMap、CHM 的写入，
 * 以及 CHM 上 "get + put" 复合操作与 merge 原子操作的差异。
 */
@RestController
@RequestMapping("/api/demos/chm")
public class ConcurrentHashMapDemoController {

    private interface ThreadTask {
        void run(int threadIndex) throws Exception;
    }

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody(required = false) Map<String, Object> req) {
        int threads = DemoSupport.clamp(req == null ? null : req.get("threads"), 8, 2, 16);
        int perThread = DemoSupport.clamp(req == null ? null : req.get("perThread"), 2000, 200, 5000);
        long expected = (long) threads * perThread;

        List<Map<String, Object>> modes = new ArrayList<Map<String, Object>>();
        modes.add(distinctPut("HashMap（并发 put）", "非线程安全：并发 put 与扩容时会互相覆盖，size 可能小于期望值",
                threads, perThread, expected, HashMap::new));
        modes.add(distinctPut("Collections.synchronizedMap", "整表一把锁：结果正确，但所有写线程串行化",
                threads, perThread, expected, () -> Collections.synchronizedMap(new HashMap<Integer, Integer>())));
        modes.add(distinctPut("ConcurrentHashMap（并发 put）", "空桶 CAS + 非空桶锁头节点：结果正确，吞吐更高",
                threads, perThread, expected, ConcurrentHashMap::new));
        modes.add(counterMode("CHM：get + put 计数", "两步复合操作不是原子的：并发下会丢失更新",
                threads, perThread, expected, false));
        modes.add(counterMode("CHM：merge 计数", "merge 在桶锁内原子完成读-改-写：结果精确",
                threads, perThread, expected, true));

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("threads", threads);
        res.put("perThread", perThread);
        res.put("expected", expected);
        res.put("modes", modes);
        return res;
    }

    private Map<String, Object> distinctPut(String name, String desc, int threads, int perThread,
                                            long expected, Supplier<Map<Integer, Integer>> supplier) {
        final Map<Integer, Integer> map = supplier.get();
        final AtomicReference<Throwable> error = new AtomicReference<Throwable>();
        long cost = runConcurrently(threads, t -> {
            for (int i = 0; i < perThread; i++) {
                map.put(t * perThread + i, i);
            }
        }, error);
        long actual = map.size();
        return mode(name, desc, actual, expected, cost, error.get());
    }

    private Map<String, Object> counterMode(String name, String desc, int threads, int perThread,
                                            long expected, boolean useMerge) {
        final ConcurrentHashMap<String, Integer> map = new ConcurrentHashMap<String, Integer>();
        final AtomicReference<Throwable> error = new AtomicReference<Throwable>();
        long cost = runConcurrently(threads, t -> {
            for (int i = 0; i < perThread; i++) {
                String key = "hot-" + (i & 3); // 4 个热点 key，制造对同一桶的竞争
                if (useMerge) {
                    map.merge(key, 1, Integer::sum);
                } else {
                    Integer v = map.get(key);
                    map.put(key, v == null ? 1 : v + 1);
                }
            }
        }, error);
        long actual = 0;
        for (Integer v : map.values()) {
            actual += v;
        }
        return mode(name, desc, actual, expected, cost, error.get());
    }

    private long runConcurrently(int threads, final ThreadTask task, final AtomicReference<Throwable> error) {
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        long begin = System.nanoTime();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    start.await();
                    task.run(idx);
                } catch (Throwable e) {
                    error.compareAndSet(null, e);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        try {
            done.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        long cost = (System.nanoTime() - begin) / 1_000_000L;
        pool.shutdownNow();
        return cost;
    }

    private Map<String, Object> mode(String name, String desc, long actual, long expected,
                                     long costMs, Throwable error) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("name", name);
        m.put("desc", desc);
        m.put("actual", actual);
        m.put("expected", expected);
        m.put("lost", Math.max(0L, expected - actual));
        m.put("exact", actual == expected);
        m.put("costMs", costMs);
        if (error != null) {
            m.put("error", error.getClass().getSimpleName() + ": " + error.getMessage());
        }
        return m;
    }
}
