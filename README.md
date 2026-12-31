# Java 学习实验室（java-learning-lab）

[![CI](https://github.com/virtual02/java-learning-lab/actions/workflows/ci.yml/badge.svg)](https://github.com/virtual02/java-learning-lab/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-8-orange)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7.18-6DB33F)](https://spring.io/projects/spring-boot)
[![Tests](https://img.shields.io/badge/tests-64%20passed-brightgreen)](#测试与质量)
[![License](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

把 Java 学习路线做成一个**可交互、可实时演示**的项目：左侧是 4 阶段知识地图，每个知识点页面包含「概念 → 深入理解 → 实时演示 → 关键结论 → 核心代码 → 常见误区 → 面试追问 → 自测」，演示区里的结果全部由后端真实 Java 代码现场执行（不是写死的动画）。

> 一句话：知识点负责讲清楚，子项目负责跑给你看。

## 快速启动

环境：JDK 8+、Maven 3.6+。**不需要 Redis / MySQL / Docker**。

```bash
cd D:/20836/Documents/java-learning-lab
mvn spring-boot:run
```

启动后打开：<http://localhost:8090/>

## 内容规模（每个知识点都按同一标准加深）

| 指标 | 数量 |
|---|---|
| 学习阶段 / 知识点 | 4 / 16 |
| 实时演示 / 手写子项目 | 15 / 8 组 |
| 正文（概念 + 深入理解） | 约 5.15 万字（深入理解 52 段） |
| 核心代码示例 | 约 1.37 万字符 |
| 面试追问（含参考答案） | 105 题，答案约 1.9 万字 |
| 自测题（含解析） | 48 题 |
| 常见误区 | 107 条 |
| 自动化测试 | 13 个测试类 · 64 个用例 |

## 内容地图

| 阶段 | 知识点 | 实时演示（后端真实执行） | 背后的手写子项目 |
|---|---|---|---|
| 阶段一 语言地基 | String 与字符串常量池 | 7 个表达式现场跑出 `==` / `equals` / `intern` 结果 | `StringDemoController` |
| | equals 与 hashCode 契约 | 概念 + 深入理解 + 面试追问 + 自测 | — |
| | 泛型与类型擦除 | 反射验证 `getClass()` 相等、`getGenericType()`、堆污染、桥方法、`ArrayStoreException` | `GenericsDemoController` |
| 阶段二 核心内功 | ArrayList 扩容机制 | 逐步插入 1~64 个元素，看 capacity 按 1.5 倍增长与复制次数 | `wheel/MiniArrayList` |
| | HashMap：数组 + 链表 + 扩容 | 输入任意 key / 预置冲突序列，逐帧看 hashCode → 扰动 → 桶下标 → 链表 → rehash | `wheel/MiniHashMap` |
| | ConcurrentHashMap 的并发设计 | 8 线程 × 2000 次真实写入，对比 HashMap / synchronizedMap / CHM 与 `get+put`、`merge` | `ConcurrentHashMapDemoController` |
| | 竞态、synchronized 与 CAS | 真实多线程跑三种计数器，对比实际结果与丢失更新数 | `ConcurrencyDemoController` |
| | AQS 原理与 ReentrantLock | 手写 MiniAQS 跑多线程抢锁：事件流展示入队、park、unpark、重入，计数零丢失 | `wheel/aqs/MiniAQS`、`MiniReentrantLock` |
| | 线程池：七个参数与任务调度 | 调 core / max / 队列 / 任务数，实时回放任务进核心线程、队列、临时线程、被拒绝的全过程 | `wheel/MiniThreadPool` |
| | JVM 运行时内存与 GC | 实时 MXBean 数据：堆、各内存池、线程数、GC 次数；可分配/释放/GC/触发 StackOverflowError | `JvmDemoController` |
| 阶段三 工程与框架 | 联合索引：最左前缀、回表与覆盖索引 | 在 240 行教学表上勾选 WHERE 与 SELECT 列，算出扫描行数、回表次数、是否覆盖索引 | `IndexDemoController` |
| | Spring 事务：传播行为与失效场景 | 真实 Spring 代理 + H2：6 个场景验证回滚、受检异常、REQUIRES_NEW、rollback-only、自调用失效 | `TxDemoService` / `TxInnerService` |
| | Spring IoC、AOP 与循环依赖 | 启动手写 mini 容器：逐条展示实例化、三级缓存暴露、注入、JDK 代理、单例池；可关闭三级缓存看启动失败 | `wheel/ioc/MiniIocContainer` 等 11 个类 |
| 阶段四 实战与冲刺 | 限流算法：令牌桶 / 滑动窗口 / 固定窗口 | 真实限流器按时间轴模拟 40 次请求，Canvas 画放行/拒绝与内部状态曲线 | `wheel/ratelimit/*` |
| | Redis 缓存：穿透、击穿与雪崩 | 内存版 Redis + 模拟数据库：60 并发下回源 60 → 1 → 0，TTL 抖动把雪崩回源从 50 降到 23 | `wheel/cache/MiniCache`、`MiniBloomFilter` |
| | 消息队列：可靠投递与幂等消费 | 手写 MiniBroker 处理 10 条消息（含重复、偶发失败、毒消息），对比无重试 / 重试 / 幂等三种策略 | `wheel/mq/MiniBroker` |

## 每个知识点页面的结构

1. **概念**：本质定义 + 关键机制 + 默认参数/术语（约 850–1250 字）
2. **深入理解**：2–4 个源码级/边界专题（如 HashMap 的扰动与容量对齐、三级缓存的第三级为何必需、JVM 对象内存布局与五类 OOM）
3. **实时演示**：调用后端真实代码，可调参数、逐步回放
4. **关键结论**：5–7 条必须记住的结论
5. **核心代码**：与讲解一一对应的 Java / SQL / Lua 片段
6. **常见误区**：5–7 条真实踩坑点，带原因与正确做法
7. **面试追问**：5–7 道高频题，答案按「考点 → 要点 → 边界」组织
8. **自测**：3 道单选题，答完即时给解析

## 实时演示接口一览

| 接口 | 说明 |
|---|---|
| `GET /api/catalog` | 知识地图（阶段 → 知识点） |
| `GET /api/point/{id}` | 单个知识点完整内容（概念、深入理解、结论、代码、误区、面试追问、自测） |
| `POST /api/demos/string/run` | 字符串常量池实验 |
| `POST /api/demos/arraylist/run` | ArrayList 扩容轨迹 |
| `POST /api/demos/hashmap/put` | MiniHashMap 逐帧步骤 |
| `POST /api/demos/concurrency/counter` | 多线程计数对比 |
| `POST /api/demos/pool/run`、`GET /api/demos/pool/{id}` | 提交线程池演示任务 / 轮询事件流 |
| `GET /api/demos/jvm/runtime`，`POST .../allocate` / `free` / `gc` / `stackoverflow` | JVM 实时内存与异常演示 |
| `POST /api/demos/index/query` | 索引命中分析 |
| `POST /api/demos/ioc/run` | mini-Spring 容器启动追踪（`circular`、`aop` 开关） |
| `POST /api/demos/ratelimit/simulate` | 三种限流算法模拟 |
| `POST /api/demos/generics/run` | 泛型擦除 / 桥方法 / Signature 反射实验 |
| `POST /api/demos/chm/run` | HashMap / synchronizedMap / CHM 并发写入对比 |
| `POST /api/demos/aqs/run` | 手写 MiniAQS 多线程抢锁（事件流 + 重入） |
| `POST /api/demos/tx/run` | Spring 事务 6 个场景（真实 H2 + 代理） |
| `POST /api/demos/redis/run` | 缓存穿透 / 击穿 / 雪崩模拟 |
| `POST /api/demos/mq/run` | MQ 重试、死信与幂等去重模拟 |

## 测试与质量

```bash
mvn test        # 64 个测试，约 10 秒
```

| 测试类 | 用例数 | 验证内容 |
|---|---|---|
| `MiniArrayListTest` | 6 | 0 → 10 → 15 → 22 → 33 → 49 扩容序列、预分配容量不扩容、扩容后元素完整 |
| `MiniHashMapTest` | 7 | 容量向上取 2 的幂、冲突链、更新覆盖、阈值触达 2 倍扩容、rehash 只可能留在原位或 `i + oldCap` |
| `MiniThreadPoolTest` | 3 | core=2/max=4/queue=2 提交 7 个任务恰好拒绝 1 个、非核心线程空闲回收而核心线程常驻、关闭后拒绝新任务 |
| `RateLimiterTest` | 7 | 令牌桶初始突发与按速率补充、滑动窗口边界淘汰、固定窗口跨窗口 2 倍突刺复现 |
| `MiniIocContainerTest` | 5 | 三级缓存解决循环依赖、关闭后抛 `BeanCurrentlyInCreationException`、JDK 代理触发前后置通知、关闭 AOP 无代理 |
| `DemoControllersTest` | 6 | 7 个字符串表达式结果、24 个元素容量 33、HashMap 演示扩容步骤、并发计数（加锁/CAS 精确）、索引左前缀/回表/覆盖索引 |
| `GenericsDemoControllerTest` | 1 | 擦除后同类、`getGenericType` 保留 Signature、有界擦除到上界、堆污染 CCE、桥方法、数组协变 `ArrayStoreException` |
| `ConcurrentHashMapDemoControllerTest` | 1 | 8 线程 × 2000 次：CHM put 与 merge 精确，CHM 上 `get + put` 丢更新 |
| `MiniAQSTest` | 6 | 4 线程抢锁计数零丢失、重入 state 1→2→1→0、非持有者 unlock 抛异常、tryLock 互斥、公平锁同样精确、事件记录 |
| `RedisCacheDemoTest` | 6 | 虚拟时钟 TTL 过期、空值缓存、布隆过滤器无漏判、穿透 60/1/0、击穿 30/1/1、雪崩 50 vs 抖动后部分回源 |
| `MqDemoControllerTest` | 3 | 三种策略成功 8/9/7、重复处理 2/2/0、死信 2/1/1；毒消息重试后进死信；重复 ID 只消费一次 |
| `TxDemoControllerTest` | 6 | `@SpringBootTest` 真实容器：RuntimeException 回滚、受检异常提交、REQUIRES_NEW 保留内层、REQUIRED 一起提交、rollback-only 抛 `UnexpectedRollbackException`、this 调用失效 |
| `ContentIntegrityTest` | 7 | 内容守门：每个知识点 concept ≥ 800 字、deep ≥ 2 段、误区 ≥ 3 条、结论 ≥ 5 条、面试题 ≥ 5 道、自测 ≥ 3 道且选项/答案合法、演示 key 一一对应（15 个）、总量阈值 |

`.github/workflows/ci.yml` 在每次 push / PR 时执行 `mvn -B test` 与 `mvn -B -DskipTests package`，上面 README 的 CI 徽章即来自该工作流。

## 项目结构

```
java-learning-lab/
├── .github/workflows/ci.yml      GitHub Actions：测试 + 打包
├── pom.xml
├── src/main/java/com/example/javalab/
│   ├── content/          ContentService / ContentController（知识内容读取）
│   ├── demo/             15 个演示接口 + PoolDemoService；tx/ 为 Spring 事务演示（真实 H2）
│   └── wheel/            手写子项目（全部是真实可运行的实现）
│       ├── MiniArrayList.java
│       ├── MiniHashMap.java
│       ├── MiniThreadPool.java
│       ├── aqs/            MiniAQS（state + CLH 队列 + park/unpark）与 MiniReentrantLock
│       ├── cache/          MiniCache（TTL / 命中统计）与 MiniBloomFilter
│       ├── mq/             MiniBroker（队列 / 重试 / 死信 / 幂等去重）
│       ├── ratelimit/      TokenBucket / SlidingWindowLimiter / FixedWindowLimiter
│       └── ioc/            mini-Spring：注解、AOP 切面、三级缓存容器与示例 Bean
├── src/main/resources/
│   ├── learning/content.json   知识内容（16 个知识点完整数据，由 content-src 生成）
│   └── static/                 index.html · styles.css · app.js · demos.js
├── content-src/                  内容源文件（每个知识点一个 JSON + meta.json + build.js）
└── src/test/java/com/example/javalab/
    ├── wheel/                  MiniArrayList / MiniHashMap / MiniThreadPool / ratelimit / ioc 测试
    ├── demo/                   DemoControllersTest
    └── content/                ContentIntegrityTest（内容完整性守门）
```

## 维护内容

知识内容按知识点拆分在 `content-src/points/*.json`，`content-src/meta.json` 定义阶段与顺序。修改任意知识点后执行（可选，需要 Node.js）：

```bash
node content-src/build.js   # 校验质量阈值并重新生成 src/main/resources/learning/content.json
mvn test                    # ContentIntegrityTest 会再次把关
```

## 怎么学（建议用法）

1. 打开首页 → 从「阶段一」开始，按编号顺序走；
2. 每个知识点先读「概念 + 深入理解」，再在演示里改参数、反复点，直到能预测输出；
3. 对照「核心代码」自己手写一遍关键片段（比如把 MiniHashMap 的 put 默写出来）；
4. 合上面板自问自答「面试追问」，讲不顺就回演示里验证；
5. 做三道自测题，答错的回到演示再试一次；左侧进度会自动记录已学知识点（存 localStorage）。

## 后续可以继续加的内容

- 更多知识点：反射与注解、Spring MVC 与 Boot 自动配置、MySQL 事务与 MVCC、JVM 类加载与 GC 调优、Netty / NIO
- 动手写代码环节：每个知识点配编码题 + 后端判题（JDK 内置 `JavaCompiler` 动态编译 + 沙箱）
- 学习进度后端持久化、按错误率推荐复习顺序
- 把 Redis / MQ 演示切换为可选的 Docker Compose 真实中间件模式（默认仍为零依赖内存模拟）
