package com.example.javalab.demo;

import com.example.javalab.wheel.ioc.MiniIocContainer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 演示控制器纯单元测试：不启动 Spring 容器，直接校验返回给前端的数据符合教学结论。
 */
class DemoControllersTest {

    @Test
    @SuppressWarnings("unchecked")
    void stringDemoMatchesCompileTimeConstantRules() {
        Map<String, Object> res = new StringDemoController().run();
        List<Map<String, Object>> items = (List<Map<String, Object>>) res.get("items");
        assertEquals(7, items.size());

        boolean[] expected = {true, false, true, true, true, false, false};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], items.get(i).get("result"), "第 " + (i + 1) + " 个表达式结果不符：" + items.get(i).get("code"));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void arrayListDemoShowsGrowthEvents() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("adds", 25);
        Map<String, Object> res = new ArrayListDemoController().run(req);

        assertEquals(25, res.get("finalSize"));
        assertEquals(33, res.get("finalCapacity"));
        assertEquals(4, res.get("growCount"));
        List<Map<String, Object>> events = (List<Map<String, Object>>) res.get("events");
        assertEquals(1, ((Number) events.get(0).get("atSize")).intValue());
        assertEquals(10, ((Number) events.get(0).get("to")).intValue());
        assertEquals(15, ((Number) events.get(1).get("to")).intValue());
        assertEquals(22, ((Number) events.get(2).get("to")).intValue());
        assertEquals(33, ((Number) events.get(3).get("to")).intValue());
    }

    @Test
    @SuppressWarnings("unchecked")
    void hashMapDemoResizesWhenThresholdExceeded() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("initialCapacity", 4);
        List<Map<String, Object>> ops = new ArrayList<Map<String, Object>>();
        for (String key : Arrays.asList("a", "b", "c", "d")) {
            Map<String, Object> op = new HashMap<String, Object>();
            op.put("key", key);
            op.put("value", key + "-value");
            ops.add(op);
        }
        req.put("ops", ops);

        Map<String, Object> res = new HashMapDemoController().put(req);
        assertEquals(8, res.get("capacity"));
        assertEquals(4, res.get("size"));
        List<com.example.javalab.wheel.MiniHashMap.Step> steps =
                (List<com.example.javalab.wheel.MiniHashMap.Step>) res.get("steps");
        assertEquals(5, steps.size(), "3 次插入 + 1 次扩容 + 第 4 次插入");
        assertEquals("RESIZE", steps.get(3).action);
    }

    @Test
    @SuppressWarnings("unchecked")
    void concurrencyDemoLocksAndCasAreExact() throws Exception {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("threads", 4);
        req.put("increments", 2000);

        Map<String, Object> res = new ConcurrencyDemoController().counter(req);
        int expected = 8000;
        assertEquals(expected, res.get("expected"));

        List<Map<String, Object>> modes = (List<Map<String, Object>>) res.get("modes");
        assertEquals(3, modes.size());
        // 无锁：结果不会超过期望值（偶尔可能刚好相等，不做小于断言以免偶发失败）
        int unlockedActual = ((Number) modes.get(0).get("actual")).intValue();
        int unlockedLost = ((Number) modes.get(0).get("lost")).intValue();
        assertTrue(unlockedActual <= expected, "无锁结果不应大于期望值");
        assertEquals(expected - unlockedActual, unlockedLost, "lost 应等于期望值减实际值");
        // synchronized 与 CAS：必须精确
        assertEquals("synchronized 加锁", modes.get(1).get("name"));
        assertEquals(expected, modes.get(1).get("actual"));
        assertEquals(0, modes.get(1).get("lost"));
        assertEquals("AtomicInteger（CAS）", modes.get(2).get("name"));
        assertEquals(expected, modes.get(2).get("actual"));
        assertEquals(0, modes.get(2).get("lost"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void indexDemoImplementsLeftmostPrefixAndCoveringIndex() {
        IndexDemoController controller = new IndexDemoController();

        // 1. 最左列 name：命中索引，覆盖索引（不查 phone），无需回表
        Map<String, Object> req = new LinkedHashMap<String, Object>();
        req.put("name", "张伟");
        Map<String, Object> res = controller.query(req);
        assertEquals(Boolean.TRUE, res.get("indexUsed"));
        assertEquals(Arrays.asList("name"), res.get("prefix"));
        assertEquals(2, res.get("matched"), "240 行中名为张伟的共 2 行");
        assertEquals(2, res.get("rowsExamined"));
        assertEquals(Boolean.TRUE, res.get("covering"));
        assertEquals(0, res.get("backToTable"));

        // 2. 查询 phone：需要回表，回表行数 = 命中行数
        req.put("selectPhone", true);
        res = controller.query(req);
        assertEquals(Boolean.FALSE, res.get("covering"));
        assertEquals(2, res.get("backToTable"));
        List<Map<String, Object>> sample = (List<Map<String, Object>>) res.get("sample");
        assertFalse(sample.isEmpty());
        assertTrue(String.valueOf(sample.get(0).get("phone")).startsWith("138"));

        // 3. name + age 两列前缀（教学数据中名为张伟的两行年龄分别为 18 和 32）
        req = new LinkedHashMap<String, Object>();
        req.put("name", "张伟");
        req.put("age", "18");
        res = controller.query(req);
        assertEquals(Arrays.asList("name", "age"), res.get("prefix"));
        assertEquals(1, res.get("matched"), "张伟 + 18 岁只命中 1 行");

        // 4. 跳过最左列：索引失效，全表扫描 240 行
        req = new LinkedHashMap<String, Object>();
        req.put("age", "19");
        res = controller.query(req);
        assertEquals(Boolean.FALSE, res.get("indexUsed"));
        assertTrue(((List<?>) res.get("prefix")).isEmpty());
        assertEquals(240, res.get("rowsExamined"));
        assertEquals(10, res.get("matched"));

        // 5. 无任何条件：全表扫描，所有行匹配
        res = controller.query(new LinkedHashMap<String, Object>());
        assertEquals(Boolean.FALSE, res.get("indexUsed"));
        assertEquals(240, res.get("rowsExamined"));
        assertEquals(240, res.get("matched"));
    }

    @Test
    void iocDemoEndpointsExposeContainerResult() {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("circular", true);
        req.put("aop", true);
        MiniIocContainer.Result ok = new IocDemoController().run(req);
        assertTrue(ok.success);
        assertNotNull(ok.call);
        assertTrue(ok.steps.size() > 10);

        req.put("circular", false);
        MiniIocContainer.Result failed = new IocDemoController().run(req);
        assertFalse(failed.success);
        assertTrue(failed.error.contains("BeanCurrentlyInCreationException"));
    }
}
