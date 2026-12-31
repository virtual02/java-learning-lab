package com.example.javalab.wheel;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MiniThreadPool 调度测试：核心线程 → 队列 → 非核心线程 → 拒绝；空闲回收；关闭拒绝新任务。
 */
class MiniThreadPoolTest {

    private static final class Event {
        final String type;
        final int workerId;
        final int taskId;

        Event(String type, int workerId, int taskId) {
            this.type = type;
            this.workerId = workerId;
            this.taskId = taskId;
        }
    }

    private static int count(List<Event> events, String type) {
        int n = 0;
        synchronized (events) {
            for (Event e : events) {
                if (type.equals(e.type)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static Event findRejected(List<Event> events) {
        synchronized (events) {
            for (Event e : events) {
                if ("REJECT".equals(e.type)) {
                    return e;
                }
            }
        }
        return null;
    }

    private static boolean waitFor(String type, int expected, List<Event> events, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (count(events, type) >= expected) {
                return true;
            }
            Thread.sleep(20);
        }
        return count(events, type) >= expected;
    }

    @Test
    void schedulesCoreThenQueueThenExtraThenRejects() throws Exception {
        List<Event> events = Collections.synchronizedList(new ArrayList<Event>());
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch finished = new CountDownLatch(6);

        MiniThreadPool pool = new MiniThreadPool(2, 4, 2, 200, new MiniThreadPool.Listener() {
            @Override
            public void onEvent(String type, int workerId, int taskId) {
                events.add(new Event(type, workerId, taskId));
            }
        });

        for (int i = 1; i <= 7; i++) {
            final int id = i;
            pool.execute(new MiniThreadPool.Task(id, new Runnable() {
                @Override
                public void run() {
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    finished.countDown();
                }
            }));
        }

        // 2 个核心线程 + 2 个队列位 + 2 个非核心线程 = 6 个被接受，第 7 个被拒绝
        assertEquals(2, pool.queueSize(), "队列应恰好装满 2 个等待任务");
        assertEquals(2, count(events, "CREATE_CORE_WORKER"));
        assertEquals(2, count(events, "ENQUEUE"));
        assertEquals(2, count(events, "CREATE_EXTRA_WORKER"));
        assertEquals(1, count(events, "REJECT"));

        Event rejected = findRejected(events);
        assertEquals(7, rejected.taskId, "第 7 个任务才应该被拒绝");

        release.countDown();
        assertTrue(finished.await(5, TimeUnit.SECONDS), "被接受的 6 个任务应全部执行完成");

        // 非核心线程空闲超过 keepAlive 后退出；核心线程继续常驻
        assertTrue(waitFor("WORKER_EXIT", 2, events, 3000), "两个非核心线程应空闲回收");
        Thread.sleep(300);
        assertEquals(2, count(events, "WORKER_EXIT"), "核心线程默认不回收，退出数应恰好为 2");
        assertEquals(6, count(events, "TASK_END"), "6 个被接受的任务各结束一次");
        assertEquals(6, count(events, "TASK_START"));
    }

    @Test
    void extraWorkerIsCreatedOnlyWhenQueueIsFull() throws Exception {
        List<Event> events = Collections.synchronizedList(new ArrayList<Event>());
        final CountDownLatch release = new CountDownLatch(1);

        MiniThreadPool pool = new MiniThreadPool(1, 3, 2, 100, new MiniThreadPool.Listener() {
            @Override
            public void onEvent(String type, int workerId, int taskId) {
                events.add(new Event(type, workerId, taskId));
            }
        });
        try {
            for (int i = 1; i <= 5; i++) {
                final int id = i;
                pool.execute(new MiniThreadPool.Task(id, new Runnable() {
                    @Override
                    public void run() {
                        try {
                            release.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                }));
            }
            // 1 个核心 + 2 个队列 + 2 个非核心 = 5，无拒绝
            assertEquals(1, count(events, "CREATE_CORE_WORKER"));
            assertEquals(2, count(events, "ENQUEUE"));
            assertEquals(2, count(events, "CREATE_EXTRA_WORKER"));
            assertEquals(0, count(events, "REJECT"));
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void shutdownNowRejectsNewTasksAndDoesNotRunThem() {
        List<Event> events = Collections.synchronizedList(new ArrayList<Event>());
        MiniThreadPool pool = new MiniThreadPool(1, 2, 1, 100, new MiniThreadPool.Listener() {
            @Override
            public void onEvent(String type, int workerId, int taskId) {
                events.add(new Event(type, workerId, taskId));
            }
        });
        pool.shutdownNow();

        final AtomicInteger ran = new AtomicInteger();
        pool.execute(new MiniThreadPool.Task(99, new Runnable() {
            @Override
            public void run() {
                ran.incrementAndGet();
            }
        }));

        assertEquals(0, ran.get(), "关闭后提交的任务不应执行");
        assertEquals(1, count(events, "REJECT"));
        Event rejected = findRejected(events);
        assertEquals(99, rejected.taskId);
    }
}
