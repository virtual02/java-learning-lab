package com.example.javalab.wheel.aqs;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.example.javalab.demo.AqsDemoController;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 手写 MiniAQS / MiniReentrantLock 的并发正确性测试。
 */
class MiniAQSTest {

    @Test
    void lockMakesCounterExactUnderContention() throws Exception {
        final MiniReentrantLock lock = new MiniReentrantLock(false);
        final int threads = 4;
        final int rounds = 2000;
        final long[] counter = new long[1];
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    for (int r = 0; r < rounds; r++) {
                        lock.lock();
                        try {
                            counter[0]++;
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
        assertTrue(done.await(20, TimeUnit.SECONDS), "多线程抢锁应在超时前完成");
        pool.shutdownNow();
        assertEquals((long) threads * rounds, counter[0], "锁生效时计数应零丢失");
    }

    @Test
    void reentrantLockTracksHoldCountAndState() {
        MiniReentrantLock lock = new MiniReentrantLock(false);
        assertFalse(lock.isHeldByCurrentThread());
        assertEquals(0, lock.getHoldCount());

        lock.lock();
        assertEquals(1, lock.getHoldCount());
        assertEquals(1, lock.getState());
        lock.lock();
        assertEquals(2, lock.getHoldCount(), "同一线程再次 lock 应重入");
        assertEquals(2, lock.getState());

        lock.unlock();
        assertEquals(1, lock.getHoldCount(), "释放一次后仍持有锁");
        assertEquals(1, lock.getState());
        assertTrue(lock.isHeldByCurrentThread());
        lock.unlock();
        assertEquals(0, lock.getHoldCount());
        assertEquals(0, lock.getState());
        assertFalse(lock.isHeldByCurrentThread());
    }

    @Test
    void unlockWithoutHoldingThrowsIllegalMonitorState() {
        final MiniReentrantLock lock = new MiniReentrantLock(false);
        assertThrows(IllegalMonitorStateException.class, lock::unlock);
    }

    @Test
    void tryLockFailsWhenAnotherThreadHoldsTheLock() throws Exception {
        final MiniReentrantLock lock = new MiniReentrantLock(false);
        lock.lock();
        final boolean[] result = {true};
        Thread t = new Thread(() -> result[0] = lock.tryLock());
        t.start();
        t.join(5000);
        assertFalse(result[0], "锁被主线程持有时，其他线程 tryLock 应失败");
        lock.unlock();
    }

    @Test
    @SuppressWarnings("unchecked")
    void controllerRunIsExactAndRecordsEvents() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("threads", 4);
        req.put("rounds", 1000);
        req.put("fair", false);
        Map<String, Object> res = new AqsDemoController().run(req);

        assertEquals(4000L, ((Number) res.get("expected")).longValue());
        assertEquals(4000L, ((Number) res.get("actual")).longValue());
        assertEquals(0L, ((Number) res.get("lost")).longValue());
        assertTrue(((Number) res.get("parkCount")).intValue() > 0, "竞争下应有线程 park");
        List<Map<String, Object>> steps = (List<Map<String, Object>>) res.get("reentrantSteps");
        assertEquals(4, steps.size());
        assertEquals(2, ((Number) steps.get(1).get("holdCount")).intValue());
        assertEquals(0, ((Number) steps.get(3).get("holdCount")).intValue());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fairLockIsAlsoExact() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("threads", 3);
        req.put("rounds", 500);
        req.put("fair", true);
        Map<String, Object> res = new AqsDemoController().run(req);
        assertEquals(1500L, ((Number) res.get("actual")).longValue());
        assertEquals(0L, ((Number) res.get("lost")).longValue());
        List<Map<String, Object>> events = (List<Map<String, Object>>) res.get("events");
        assertFalse(events.isEmpty(), "应记录到锁事件");
    }
}
