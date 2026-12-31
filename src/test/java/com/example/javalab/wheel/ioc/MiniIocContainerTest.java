package com.example.javalab.wheel.ioc;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 手写 mini-Spring 容器测试：三级缓存解决循环依赖、AOP 代理、关闭三级缓存后的报错。
 */
class MiniIocContainerTest {

    private static final List<Class<?>> CLASSES = Arrays.<Class<?>>asList(
            OrderServiceImpl.class,
            UserServiceImpl.class,
            LogAspect.class,
            CircularA.class,
            CircularB.class
    );

    private MiniIocContainer.BeanInfo bean(MiniIocContainer.Result result, String name) {
        for (MiniIocContainer.BeanInfo b : result.beans) {
            if (name.equals(b.name)) {
                return b;
            }
        }
        return null;
    }

    @Test
    void startsSuccessfullyWithCircularDependencyAndAop() {
        MiniIocContainer container = new MiniIocContainer(CLASSES, true, true);
        MiniIocContainer.Result result = container.start();

        assertTrue(result.success, "开启三级缓存时应启动成功");
        assertNull(result.error);
        assertEquals(4, result.beans.size(), "四个 @MiniComponent：两个 Service 和 CircularA/B");

        MiniIocContainer.BeanInfo user = bean(result, "userServiceImpl");
        MiniIocContainer.BeanInfo order = bean(result, "orderServiceImpl");
        assertNotNull(user);
        assertNotNull(order);
        assertTrue(user.proxied, "有接口的 Bean 应被 JDK 动态代理包装");
        assertTrue(order.proxied);
        assertEquals("orderService", user.deps);
        assertFalse(bean(result, "circularA").proxied, "CircularA 没有接口，无法使用 JDK 动态代理");
    }

    @Test
    void stepTimelineShowsThreeLevelCacheAndInjection() {
        MiniIocContainer container = new MiniIocContainer(CLASSES, true, true);
        MiniIocContainer.Result result = container.start();

        int exposeA = 0;
        int earlyRef = 0;
        int injectA = 0;
        boolean sawProxy = false;
        for (MiniIocContainer.Step step : result.steps) {
            if ("EXPOSE_EARLY".equals(step.type) && "circularA".equals(step.bean)) {
                exposeA++;
            }
            if ("EARLY_REF".equals(step.type) && "circularA".equals(step.bean)) {
                earlyRef++;
            }
            if ("INJECT".equals(step.type) && "circularB".equals(step.bean)
                    && step.message.contains("circularA") && step.message.contains("早期引用")) {
                injectA++;
            }
            if ("PROXY".equals(step.type)) {
                sawProxy = true;
            }
        }
        assertEquals(1, exposeA, "CircularA 实例化后应放入三级缓存提前暴露");
        assertEquals(1, earlyRef, "CircularB 注入 A 时应从三级缓存拿到早期引用");
        assertEquals(1, injectA, "注入 CircularB 的 circularA 字段应拿到早期引用");
        assertTrue(sawProxy, "应记录 AOP 代理生成步骤");
    }

    @Test
    void proxiedCallInvokesAspectAroundTarget() {
        MiniIocContainer container = new MiniIocContainer(CLASSES, true, true);
        MiniIocContainer.Result result = container.start();

        assertNotNull(result.call);
        String returned = String.valueOf(result.call.get("result"));
        assertEquals("userService → 已为 小明 创建订单（order-service）", returned);

        @SuppressWarnings("unchecked")
        List<String> logs = (List<String>) result.call.get("logs");
        assertNotNull(logs);
        assertEquals(4, logs.size(), "外层 userService 与内层 orderService 各触发一次前后置通知");
        assertTrue(logs.get(0).startsWith("【前置通知】准备调用 UserServiceImpl.createOrder"));
        assertTrue(logs.get(logs.size() - 1).startsWith("【后置通知】方法返回：userService"));
    }

    @Test
    void circularDependencyFailsWhenThreeLevelCacheDisabled() {
        MiniIocContainer container = new MiniIocContainer(CLASSES, false, true);
        MiniIocContainer.Result result = container.start();

        assertFalse(result.success);
        assertNotNull(result.error);
        assertTrue(result.error.contains("BeanCurrentlyInCreationException"), "错误信息应指出循环依赖");
        assertTrue(result.error.contains("circularA") && result.error.contains("circularB"));
        assertNull(result.call);

        MiniIocContainer.Step last = result.steps.get(result.steps.size() - 1);
        assertEquals("ERROR", last.type);
        assertTrue(last.message.contains("三级缓存已关闭"));
    }

    @Test
    void aopCanBeDisabled() {
        MiniIocContainer container = new MiniIocContainer(CLASSES, true, false);
        MiniIocContainer.Result result = container.start();

        assertTrue(result.success);
        for (MiniIocContainer.BeanInfo b : result.beans) {
            assertFalse(b.proxied, "关闭 AOP 后不应有代理对象：" + b.name);
        }
        @SuppressWarnings("unchecked")
        List<String> logs = (List<String>) result.call.get("logs");
        assertNotNull(logs);
        assertTrue(logs.isEmpty(), "关闭 AOP 后切面日志应为空");
        assertEquals("userService → 已为 小明 创建订单（order-service）", result.call.get("result"));
    }
}
