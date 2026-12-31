package com.example.javalab.demo;

import com.example.javalab.wheel.cache.MiniBloomFilter;
import com.example.javalab.wheel.cache.MiniCache;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Redis 缓存三大问题演示：用 MiniCache 模拟 Redis、用带延迟的模拟数据库统计真实回源次数。
 * 不依赖真实 Redis，启动即可运行；逻辑与 Redis 上的 Cache-Aside 完全对应。
 */
@RestController
@RequestMapping("/api/demos/redis")
public class RedisCacheDemoController {

    private static final String HOT_KEY = "product:hot";
    private static final String HOT_VALUE = "iPhone 16 Pro";
    private static final String MISSING_KEY = "product:9999";

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody(required = false) Map<String, Object> req) {
        String scenario = req == null || req.get("scenario") == null
                ? "penetration" : String.valueOf(req.get("scenario"));
        int requests = DemoSupport.clamp(req == null ? null : req.get("requests"), 60, 10, 200);
        int concurrency = DemoSupport.clamp(req == null ? null : req.get("concurrency"), 60, 10, 120);

        switch (scenario) {
            case "breakdown":
                return breakdown(concurrency);
            case "avalanche":
                return avalanche();
            case "penetration":
            default:
                return penetration(requests);
        }
    }

    // ==================== 缓存穿透 ====================
    private Map<String, Object> penetration(int requests) {
        List<Map<String, Object>> modes = new ArrayList<Map<String, Object>>();

        // 1. 无防护：每次都查库
        {
            MiniCache cache = new MiniCache(System::currentTimeMillis);
            SimDb db = new SimDb();
            for (int i = 0; i < requests; i++) {
                MiniCache.Lookup l = cache.get(MISSING_KEY);
                if (!l.hit) {
                    Object v = db.loadProduct("9999");
                    if (v != null) {
                        cache.put(MISSING_KEY, v, 60_000);
                    }
                }
            }
            modes.add(mode("无防护", "查不存在的数据，缓存和数据库都没有，每次请求都落到数据库",
                    db.loads.get(), cache.hits(), requests, null));
        }

        // 2. 缓存空值：第一次查库后把 null 也写入缓存（短 TTL）
        {
            MiniCache cache = new MiniCache(System::currentTimeMillis);
            SimDb db = new SimDb();
            for (int i = 0; i < requests; i++) {
                MiniCache.Lookup l = cache.get(MISSING_KEY);
                if (!l.hit) {
                    Object v = db.loadProduct("9999");
                    cache.put(MISSING_KEY, v, 60_000); // value 为 null 时内部存 NULL 哨兵
                }
            }
            modes.add(mode("缓存空值", "第一次回源后把 null 也缓存起来（短 TTL），后续请求命中空值直接返回",
                    db.loads.get(), cache.hits(), requests, null));
        }

        // 3. 布隆过滤器：不存在的 key 在入口被拦截，连缓存都不查
        {
            MiniBloomFilter bloom = new MiniBloomFilter(1000, 0.01);
            for (int i = 1; i <= 50; i++) {
                bloom.add("product:" + i);
            }
            MiniCache cache = new MiniCache(System::currentTimeMillis);
            SimDb db = new SimDb();
            int blocked = 0;
            for (int i = 0; i < requests; i++) {
                if (!bloom.mightContain(MISSING_KEY)) {
                    blocked++;
                    continue;
                }
                MiniCache.Lookup l = cache.get(MISSING_KEY);
                if (!l.hit) {
                    Object v = db.loadProduct("9999");
                    cache.put(MISSING_KEY, v, 60_000);
                }
            }
            modes.add(mode("布隆过滤器", "位数组 + k 个哈希：判断“一定不存在”就直接拦截",
                    db.loads.get(), cache.hits(), requests,
                    "拦截 " + blocked + " 次（位数组 " + bloom.getBitSize() + " bit，k=" + bloom.getHashCount() + "）"));
        }

        Map<String, Object> res = base("penetration", "缓存穿透：大量请求查询不存在的商品 " + MISSING_KEY);
        res.put("modes", modes);
        res.put("conclusion", "不存在的 key 无论查多少次数据库都没有结果：无防护时每次请求都回源；缓存空值把回源降到 1 次；布隆过滤器在入口直接拦掉，连 Redis 都不用查。");
        return res;
    }

    // ==================== 缓存击穿 ====================
    private Map<String, Object> breakdown(int concurrency) {
        List<Map<String, Object>> modes = new ArrayList<Map<String, Object>>();

        // 1. 无防护：热点 key 过期，全部并发同时回源
        {
            final MiniCache cache = new MiniCache(System::currentTimeMillis);
            final SimDb db = new SimDb();
            final CountDownLatch allChecked = new CountDownLatch(concurrency);
            runConcurrently(concurrency, i -> {
                MiniCache.Lookup l = cache.get(HOT_KEY);
                // 等所有线程都完成“查缓存”再一起回源，模拟同一瞬间到达的并发请求
                allChecked.countDown();
                allChecked.await(5, TimeUnit.SECONDS);
                if (!l.hit) {
                    String v = db.loadHot();
                    cache.put(HOT_KEY, v, 60_000);
                }
            });
            modes.add(mode("无防护", "热点 key 过期瞬间，所有并发请求同时未命中并查库",
                    db.loads.get(), cache.hits(), concurrency, null));
        }

        // 2. 互斥重建：抢到锁的线程查库重建，其余线程等锁后重读缓存
        {
            final MiniCache cache = new MiniCache(System::currentTimeMillis);
            final SimDb db = new SimDb();
            final ReentrantLock rebuildLock = new ReentrantLock();
            runConcurrently(concurrency, i -> {
                MiniCache.Lookup l = cache.get(HOT_KEY);
                if (l.hit) {
                    return;
                }
                rebuildLock.lock();
                try {
                    l = cache.get(HOT_KEY); // 双重检查：等锁期间别人可能已经重建好
                    if (!l.hit) {
                        String v = db.loadHot();
                        cache.put(HOT_KEY, v, 60_000);
                    }
                } finally {
                    rebuildLock.unlock();
                }
            });
            modes.add(mode("互斥重建", "未命中后抢锁，抢到的线程二次检查缓存再查库，其余线程等锁后重读缓存",
                    db.loads.get(), cache.hits(), concurrency, null));
        }

        // 3. 逻辑过期：value 里带过期时间，过期后返回旧值，只让一个线程重建
        {
            final SimDb db = new SimDb();
            final AtomicReference<Logical> ref =
                    new AtomicReference<Logical>(new Logical(HOT_VALUE, System.currentTimeMillis() - 1000));
            final AtomicBoolean rebuilding = new AtomicBoolean(false);
            final AtomicInteger stale = new AtomicInteger();
            runConcurrently(concurrency, i -> {
                Logical cur = ref.get();
                if (System.currentTimeMillis() > cur.expireAt) {
                    stale.incrementAndGet();
                    if (rebuilding.compareAndSet(false, true)) {
                        try {
                            String v = db.loadHot();
                            ref.set(new Logical(v, System.currentTimeMillis() + 60_000));
                        } finally {
                            rebuilding.set(false);
                        }
                    }
                }
            });
            modes.add(mode("逻辑过期", "value 带逻辑过期时间：过期后先返回旧值，只让一个线程重建，其他请求不等待",
                    db.loads.get(), concurrency - db.loads.get(), concurrency,
                    "读到逻辑过期的请求 " + stale.get() + " 个，其中 1 个线程查库重建，数据库只被查了 " + db.loads.get() + " 次"));
        }

        Map<String, Object> res = base("breakdown", "缓存击穿：热点 key " + HOT_KEY + " 过期瞬间，" + concurrency + " 个并发请求同时到来");
        res.put("modes", modes);
        res.put("conclusion", "同一个热点 key 过期，无防护时 " + concurrency + " 个请求全部回源；互斥重建和逻辑过期都把数据库查询降到 1 次——前者让请求等锁，后者让请求先拿旧值。");
        return res;
    }

    // ==================== 缓存雪崩 ====================
    private Map<String, Object> avalanche() {
        final int keys = 50;
        final long baseTtl = 30_000L;
        List<Map<String, Object>> modes = new ArrayList<Map<String, Object>>();

        // 1. 统一 TTL：60 秒后全部过期，下一次访问全部回源
        {
            long[] now = {0L};
            MiniCache cache = new MiniCache(() -> now[0]);
            SimDb db = new SimDb();
            for (int i = 0; i < keys; i++) {
                String key = "product:" + i;
                cache.get(key);
                cache.put(key, db.loadNumber(), baseTtl);
            }
            db.loads.set(0);
            cache.resetStats();
            now[0] = 60_000L;
            for (int i = 0; i < keys; i++) {
                String key = "product:" + i;
                MiniCache.Lookup l = cache.get(key);
                if (!l.hit) {
                    cache.put(key, db.loadNumber(), baseTtl);
                }
            }
            modes.add(mode("统一 TTL", "50 个 key 都在同一时刻写入、TTL 都是 30 秒，60 秒后集体过期",
                    db.loads.get(), cache.hits(), keys, null));
        }

        // 2. TTL 加随机抖动：过期时间打散，同一时刻只有一部分 key 失效
        {
            long[] now = {0L};
            MiniCache cache = new MiniCache(() -> now[0]);
            SimDb db = new SimDb();
            Random random = new Random(42);
            for (int i = 0; i < keys; i++) {
                String key = "product:" + i;
                cache.get(key);
                cache.put(key, db.loadNumber(), baseTtl + random.nextInt(60_000));
            }
            db.loads.set(0);
            cache.resetStats();
            now[0] = 60_000L;
            for (int i = 0; i < keys; i++) {
                String key = "product:" + i;
                MiniCache.Lookup l = cache.get(key);
                if (!l.hit) {
                    cache.put(key, db.loadNumber(), baseTtl + random.nextInt(60_000));
                }
            }
            modes.add(mode("TTL + 随机抖动", "TTL = 30s + random(0~60s)，过期时间被打散，同一时刻只有部分 key 失效",
                    db.loads.get(), cache.hits(), keys, null));
        }

        Map<String, Object> res = base("avalanche", "缓存雪崩：50 个 key 在同一时刻写入，模拟 60 秒后的一轮访问");
        res.put("modes", modes);
        res.put("conclusion", "统一 TTL 让 50 个 key 集体过期，数据库瞬间承受全部回源；给 TTL 加随机抖动后同一时刻只有一部分 key 过期，回源量明显下降。生产上还应配合多级缓存、Redis 高可用和限流降级。");
        return res;
    }

    // ==================== 工具 ====================
    private static Map<String, Object> base(String scenario, String title) {
        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("scenario", scenario);
        res.put("title", title);
        return res;
    }

    private static Map<String, Object> mode(String name, String desc, long dbLoads, long cacheHits,
                                            long total, String extra) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("name", name);
        m.put("desc", desc);
        m.put("dbLoads", dbLoads);
        m.put("cacheHits", cacheHits);
        m.put("total", total);
        if (extra != null) {
            m.put("extra", extra);
        }
        return m;
    }

    private static void runConcurrently(int threads, final IntTask task) {
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                try {
                    start.await();
                    task.run(idx);
                } catch (Exception ignore) {
                    // 演示场景忽略单个任务异常
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        try {
            done.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
    }

    private interface IntTask {
        void run(int index) throws Exception;
    }

    private static final class Logical {
        final String data;
        final long expireAt;

        Logical(String data, long expireAt) {
            this.data = data;
            this.expireAt = expireAt;
        }
    }

    /** 带延迟的模拟数据库：loads 记录真实回源次数 */
    private static final class SimDb {
        final AtomicInteger loads = new AtomicInteger();

        Object loadProduct(String id) {
            loads.incrementAndGet();
            sleepQuietly(1);
            return "9999".equals(id) ? null : "product-" + id;
        }

        String loadHot() {
            loads.incrementAndGet();
            sleepQuietly(20);
            return HOT_VALUE;
        }

        long loadNumber() {
            loads.incrementAndGet();
            sleepQuietly(1);
            return 1L;
        }

        private static void sleepQuietly(long ms) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
