package com.example.javalab.demo;

import com.example.javalab.wheel.aqs.MiniReentrantLock;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * AQS 演示：用真实的 MiniReentrantLock（基于手写 MiniAQS）让多个线程抢锁累加，
 * 记录排队、park、unpark 事件，并验证重入计数与最终结果零丢失。
 */
@RestController
@RequestMapping("/api/demos/aqs")
public class AqsDemoController {

    private static final int MAX_EVENTS = 60;

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody(required = false) Map<String, Object> req) {
        int threads = DemoSupport.clamp(req == null ? null : req.get("threads"), 4, 2, 8);
        int rounds = DemoSupport.clamp(req == null ? null : req.get("rounds"), 2000, 100, 20000);
        boolean fair = req != null && Boolean.TRUE.equals(req.get("fair"));

        final MiniReentrantLock lock = new MiniReentrantLock(fair);
        final List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
        lock.setListener(new MiniReentrantLock.EventListener() {
            @Override
            public void onEvent(MiniReentrantLock.Event e) {
                synchronized (events) {
                    if (events.size() >= MAX_EVENTS) {
                        return;
                    }
                    Map<String, Object> m = new LinkedHashMap<String, Object>();
                    m.put("t", e.t);
                    m.put("thread", e.thread);
                    m.put("action", e.action);
                    m.put("state", e.state);
                    m.put("queueLength", e.queueLength);
                    events.add(m);
                }
            }
        });

        // 故意用普通数组：没有锁的话 counter[0]++ 会丢更新，锁生效才能得到精确结果
        final long[] counter = new long[1];
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        long begin = System.nanoTime();
        for (int i = 0; i < threads; i++) {
            final int idx = i + 1;
            pool.submit(() -> {
                Thread.currentThread().setName("T" + idx);
                try {
                    start.await();
                    for (int r = 0; r < rounds; r++) {
                        lock.lock();
                        try {
                            counter[0]++;
                            if (r < 2) {
                                // 前两轮让临界区慢一点，方便观察到排队与 park
                                Thread.sleep(2);
                            }
                        } finally {
                            lock.unlock();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        boolean finished;
        try {
            finished = done.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            finished = false;
        }
        long elapsedMs = (System.nanoTime() - begin) / 1_000_000L;
        pool.shutdownNow();

        long expected = (long) threads * rounds;
        long actual = counter[0];

        // 重入演示：同一线程连续 lock 两次，state 依次为 1 → 2 → 1 → 0
        MiniReentrantLock reentrant = new MiniReentrantLock(false);
        List<Map<String, Object>> reentrantSteps = new ArrayList<Map<String, Object>>();
        reentrant.lock();
        reentrantSteps.add(step("lock()", reentrant.getHoldCount(), reentrant.getState()));
        reentrant.lock();
        reentrantSteps.add(step("lock() 再次（重入）", reentrant.getHoldCount(), reentrant.getState()));
        reentrant.unlock();
        reentrantSteps.add(step("unlock() 一次", reentrant.getHoldCount(), reentrant.getState()));
        reentrant.unlock();
        reentrantSteps.add(step("unlock() 第二次", reentrant.getHoldCount(), reentrant.getState()));

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("threads", threads);
        res.put("rounds", rounds);
        res.put("fair", fair);
        res.put("finished", finished);
        res.put("expected", expected);
        res.put("actual", actual);
        res.put("lost", expected - actual);
        res.put("elapsedMs", elapsedMs);
        res.put("parkCount", lock.getParkCount());
        res.put("unparkCount", lock.getUnparkCount());
        res.put("maxQueueLength", lock.getMaxQueueLength());
        res.put("events", events);
        res.put("reentrantSteps", reentrantSteps);
        return res;
    }

    private static Map<String, Object> step(String action, int holdCount, int state) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("action", action);
        m.put("holdCount", holdCount);
        m.put("state", state);
        return m;
    }
}
