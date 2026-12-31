package com.example.javalab.wheel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 手写线程池（ThreadPoolExecutor 核心逻辑简化版），用于演示任务调度过程：
 * 核心线程 → 工作队列 → 非核心线程 → 拒绝策略。
 * 每个关键动作都会回调 Listener，供前端实时回放。
 */
public class MiniThreadPool {

    public interface Listener {
        /** type: CREATE_CORE_WORKER / CREATE_EXTRA_WORKER / ENQUEUE / DEQUEUE / TASK_START / TASK_END / REJECT / WORKER_EXIT */
        void onEvent(String type, int workerId, int taskId);
    }

    public static class Task implements Runnable {
        public final int id;
        private final Runnable body;

        public Task(int id, Runnable body) {
            this.id = id;
            this.body = body;
        }

        @Override
        public void run() {
            body.run();
        }
    }

    private final int coreSize;
    private final int maxSize;
    private final int queueCapacity;
    private final long keepAliveMs;
    private final LinkedBlockingQueue<Task> queue = new LinkedBlockingQueue<Task>();
    private final Set<Worker> workers = new LinkedHashSet<Worker>();
    private final Object lock = new Object();
    private final Listener listener;
    private final AtomicInteger workerSeq = new AtomicInteger();
    private final AtomicBoolean stopped = new AtomicBoolean(false);

    public MiniThreadPool(int coreSize, int maxSize, int queueCapacity, long keepAliveMs, Listener listener) {
        this.coreSize = coreSize;
        this.maxSize = maxSize;
        this.queueCapacity = queueCapacity;
        this.keepAliveMs = keepAliveMs;
        this.listener = listener;
    }

    public void execute(Task task) {
        synchronized (lock) {
            if (stopped.get()) {
                listener.onEvent("REJECT", 0, task.id);
                return;
            }
            // 1. 核心线程还没满 → 新建核心线程执行
            if (workers.size() < coreSize) {
                addWorker(task, true);
                return;
            }
            // 2. 核心线程都忙 → 尝试入队
            if (queueCapacity > 0 && queue.size() < queueCapacity) {
                queue.offer(task);
                listener.onEvent("ENQUEUE", 0, task.id);
                return;
            }
            // 3. 队列也满了 → 线程数未达上限就新建非核心线程
            if (workers.size() < maxSize) {
                addWorker(task, false);
                return;
            }
            // 4. 队列满且线程数到上限 → 拒绝
            listener.onEvent("REJECT", 0, task.id);
        }
    }

    private void addWorker(Task firstTask, boolean core) {
        Worker w = new Worker(workerSeq.incrementAndGet(), core, firstTask);
        workers.add(w);
        listener.onEvent(core ? "CREATE_CORE_WORKER" : "CREATE_EXTRA_WORKER", w.id, firstTask.id);
        w.start();
    }

    public int queueSize() {
        return queue.size();
    }

    public void shutdownNow() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        synchronized (lock) {
            for (Worker w : new ArrayList<Worker>(workers)) {
                w.interrupt();
            }
            workers.clear();
        }
    }

    private class Worker extends Thread {
        final int id;
        final boolean coreWorker;
        Task firstTask;

        Worker(int id, boolean coreWorker, Task firstTask) {
            super("mini-pool-worker-" + id);
            this.id = id;
            this.coreWorker = coreWorker;
            this.firstTask = firstTask;
            setDaemon(true);
        }

        @Override
        public void run() {
            Task task = firstTask;
            firstTask = null;
            try {
                while (true) {
                    if (task == null) {
                        if (coreWorker) {
                            // 核心线程：队列空就一直等
                            task = queue.take();
                        } else {
                            // 非核心线程：空闲超过 keepAlive 就回收自己
                            task = queue.poll(keepAliveMs, TimeUnit.MILLISECONDS);
                            if (task == null) {
                                synchronized (lock) {
                                    workers.remove(this);
                                }
                                if (!stopped.get()) {
                                    listener.onEvent("WORKER_EXIT", id, -1);
                                }
                                return;
                            }
                        }
                        listener.onEvent("DEQUEUE", id, task.id);
                    }
                    listener.onEvent("TASK_START", id, task.id);
                    try {
                        task.run();
                    } catch (Throwable ignore) {
                        // 演示任务不抛异常，这里吞掉保证线程可复用
                    }
                    listener.onEvent("TASK_END", id, task.id);
                    task = null;
                }
            } catch (InterruptedException e) {
                // shutdownNow 中断：直接退出
            }
        }
    }
}
