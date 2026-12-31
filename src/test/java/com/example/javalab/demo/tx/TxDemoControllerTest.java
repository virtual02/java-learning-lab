package com.example.javalab.demo.tx;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spring 事务演示测试：启动真实的 Spring 容器（H2 + DataSourceTransactionManager + AOP 代理），
 * 校验每种场景下表里最终留下的数据与真实事务回调。
 */
@SpringBootTest
class TxDemoControllerTest {

    @Autowired
    private TxDemoController controller;

    @SuppressWarnings("unchecked")
    private Map<String, Object> run(String scenario) {
        Map<String, Object> req = new HashMap<String, Object>();
        req.put("scenario", scenario);
        return controller.run(req);
    }

    @Test
    @SuppressWarnings("unchecked")
    void runtimeExceptionRollsBack() {
        Map<String, Object> res = run("rollback");
        assertEquals(Collections.emptyList(), res.get("rows"));
        assertEquals("IllegalStateException", res.get("errorType"));
        List<String> steps = (List<String>) res.get("steps");
        assertTrue(steps.toString().contains("ROLLED_BACK"), "应记录到真实回滚回调");
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkedExceptionCommitsByDefault() {
        Map<String, Object> res = run("checked");
        assertEquals(Collections.singletonList("A-checked"), res.get("rows"));
        assertEquals("IOException", res.get("errorType"));
        List<String> steps = (List<String>) res.get("steps");
        assertTrue(steps.toString().contains("COMMITTED"), "受检异常默认提交");
    }

    @Test
    @SuppressWarnings("unchecked")
    void requiresNewKeepsInnerTransaction() {
        Map<String, Object> res = run("requiresNew");
        assertEquals(Collections.singletonList("B-inner"), res.get("rows"), "内层 REQUIRES_NEW 已提交，外层回滚不影响它");
        assertEquals("IllegalStateException", res.get("errorType"));
        List<String> steps = (List<String>) res.get("steps");
        assertTrue(steps.toString().contains("B-inner 事务结束 → COMMITTED"));
        assertTrue(steps.toString().contains("A-outer 事务结束 → ROLLED_BACK"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void requiredJoinsOuterTransaction() {
        Map<String, Object> res = run("requiredJoin");
        assertEquals(Arrays.asList("A-outer", "B-inner"), res.get("rows"));
        assertNull(res.get("errorType"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void caughtInnerExceptionMarksRollbackOnly() {
        Map<String, Object> res = run("rollbackOnly");
        assertEquals(Collections.emptyList(), res.get("rows"), "共享事务被标记 rollback-only，整体回滚");
        assertEquals("UnexpectedRollbackException", res.get("errorType"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void selfInvocationBypassesProxy() {
        Map<String, Object> res = run("selfInvocation");
        assertEquals(Collections.singletonList("A-required"), res.get("rows"), "this 调用不经过代理，数据不会回滚");
        assertEquals("IllegalStateException", res.get("errorType"));
        List<String> steps = (List<String>) res.get("steps");
        assertTrue(steps.toString().contains("无事务上下文"), "自调用时没有事务上下文");
    }
}
