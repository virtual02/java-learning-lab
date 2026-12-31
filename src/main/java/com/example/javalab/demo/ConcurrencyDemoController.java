package com.example.javalab.demo;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 真实多线程自增：无锁 i++ / synchronized / AtomicInteger(CAS) 三种写法对比。
 */
@RestController
@RequestMapping("/api/demos/concurrency")
public class ConcurrencyDemoController {

    @PostMapping("/counter")
    public Map<String, Object> counter(@RequestBody(required = false) Map<String, Object> req) throws Exception {
        int threads = DemoSupport.clamp(req == null ? null : req.get("threads"), 8, 1, 32);
        int increments = DemoSupport.clamp(req == null ? null : req.get("increments"), 50000, 1000, 200000);

        List<Map<String, Object>> modes = new ArrayList<Map<String, Object>>();
        modes.add(runMode("无锁 i++", threads, increments, 0,
                "读-改-写三步不是原子的，多个线程读到相同旧值后互相覆盖，结果小于期望值"));
        modes.add(runMode("synchronized 加锁", threads, increments, 1,
                "同一时刻只有一个线程能进入临界区，结果准确；线程竞争时会阻塞等待"));
        modes.add(runMode("AtomicInteger（CAS）", threads, increments, 2,
                "不加锁，靠 CPU 的 CAS 指令自旋重试，低竞争下吞吐更高"));

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("threads", threads);
        res.put("increments", increments);
        res.put("expected", threads * increments);
        res.put("modes", modes);
        return res;
    }

    private Map<String, Object> runMode(final String name, final int threads, final int increments,
                                        final int mode, final String note) throws InterruptedException {
        final int[] shared = {0};
        final AtomicInteger atomic = new AtomicInteger(0);
        final Object lock = new Object();
        final CountDownLatch ready = new CountDownLatch(threads);
        final CountDownLatch go = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    ready.countDown();
                    try {
                        go.await();
                    } catch (InterruptedException e) {
                        return;
                    }
                    for (int j = 0; j < increments; j++) {
                        if (mode == 0) {
                            shared[0]++;
                        } else if (mode == 1) {
                            synchronized (lock) {
                                shared[0]++;
                            }
                        } else {
                            atomic.incrementAndGet();
                        }
                    }
                    done.countDown();
                }
            }, "counter-" + mode + "-" + i);
            t.setDaemon(true);
            t.start();
        }

        ready.await();
        long start = System.nanoTime();
        go.countDown();
        done.await();
        long costMs = (System.nanoTime() - start) / 1000000L;

        int actual = mode == 2 ? atomic.get() : shared[0];
        int expected = threads * increments;

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("name", name);
        res.put("actual", actual);
        res.put("expected", expected);
        res.put("lost", Math.max(0, expected - actual));
        res.put("costMs", costMs);
        res.put("note", note);
        return res;
    }
}
