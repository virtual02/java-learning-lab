package com.example.javalab.demo;

import com.example.javalab.wheel.MiniThreadPool;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 管理线程池演示任务：异步执行，前端轮询 /api/demos/pool/{id} 读取事件流。
 */
@Service
public class PoolDemoService {

    private final Map<String, PoolJob> jobs = new ConcurrentHashMap<String, PoolJob>();

    public Map<String, Object> start(Map<String, Object> req) {
        int core = DemoSupport.clamp(req.get("core"), 2, 1, 4);
        int max = DemoSupport.clamp(req.get("max"), 4, core, 8);
        int queueCap = DemoSupport.clamp(req.get("queue"), 2, 0, 6);
        int total = DemoSupport.clamp(req.get("tasks"), 6, 1, 12);
        long durationMs = DemoSupport.clampLong(req.get("durationMs"), 1500, 300, 3000);

        final PoolJob job = new PoolJob();
        job.id = UUID.randomUUID().toString().substring(0, 8);
        job.total = total;
        job.core = core;
        job.max = max;
        job.queueCapacity = queueCap;
        job.durationMs = durationMs;
        job.startAt = System.currentTimeMillis();

        MiniThreadPool pool = new MiniThreadPool(core, max, queueCap, 700L, new MiniThreadPool.Listener() {
            @Override
            public void onEvent(String type, int workerId, int taskId) {
                Map<String, Object> ev = new LinkedHashMap<String, Object>();
                ev.put("t", System.currentTimeMillis() - job.startAt);
                ev.put("type", type);
                ev.put("worker", workerId);
                ev.put("task", taskId);
                job.events.add(ev);
                if ("REJECT".equals(type)) {
                    job.rejected.incrementAndGet();
                }
                if ("TASK_END".equals(type)) {
                    job.finished.incrementAndGet();
                }
                if (job.finished.get() + job.rejected.get() >= job.total && "DONE".equals(job.status.get()) == false) {
                    job.endAt = System.currentTimeMillis() - job.startAt;
                    job.status.set("DONE");
                }
            }
        });
        job.pool = pool;
        jobs.put(job.id, job);

        for (int i = 1; i <= total; i++) {
            final long d = durationMs;
            pool.execute(new MiniThreadPool.Task(i, new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(d);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }));
        }

        // 清理过期的已完成任务，避免 Map 无限增长
        if (jobs.size() > 30) {
            Iterator<Map.Entry<String, PoolJob>> it = jobs.entrySet().iterator();
            while (it.hasNext() && jobs.size() > 20) {
                PoolJob old = it.next().getValue();
                if ("DONE".equals(old.status.get())) {
                    it.remove();
                }
            }
        }

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("jobId", job.id);
        res.put("config", config(job));
        return res;
    }

    public Map<String, Object> snapshot(String id) {
        PoolJob job = jobs.get(id);
        if (job == null) {
            return null;
        }
        if ("DONE".equals(job.status.get()) && job.pool != null) {
            job.pool.shutdownNow();
        }
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("jobId", job.id);
        res.put("status", job.status.get());
        res.put("elapsedMs", job.endAt != null ? job.endAt : System.currentTimeMillis() - job.startAt);
        res.put("config", config(job));
        synchronized (job.events) {
            res.put("events", new ArrayList<Map<String, Object>>(job.events));
        }
        Map<String, Object> summary = new LinkedHashMap<String, Object>();
        summary.put("total", job.total);
        summary.put("finished", job.finished.get());
        summary.put("rejected", job.rejected.get());
        res.put("summary", summary);
        return res;
    }

    private Map<String, Object> config(PoolJob job) {
        Map<String, Object> cfg = new LinkedHashMap<String, Object>();
        cfg.put("corePoolSize", job.core);
        cfg.put("maxPoolSize", job.max);
        cfg.put("queueCapacity", job.queueCapacity);
        cfg.put("taskCount", job.total);
        cfg.put("durationMs", job.durationMs);
        return cfg;
    }

    private static class PoolJob {
        String id;
        int total;
        int core;
        int max;
        int queueCapacity;
        long durationMs;
        long startAt;
        volatile Long endAt;
        final List<Map<String, Object>> events = Collections.synchronizedList(new ArrayList<Map<String, Object>>());
        final AtomicInteger finished = new AtomicInteger();
        final AtomicInteger rejected = new AtomicInteger();
        final AtomicReference<String> status = new AtomicReference<String>("RUNNING");
        MiniThreadPool pool;
    }
}
