package com.example.javalab.demo;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 泛型演示的纯单元测试：不启动 Spring 容器，直接校验反射得到的真实结果。
 */
class GenericsDemoControllerTest {

    @Test
    @SuppressWarnings("unchecked")
    void reflectionResultsMatchErasureRules() {
        Map<String, Object> res = new GenericsDemoController().run();
        List<Map<String, Object>> items = (List<Map<String, Object>>) res.get("items");
        assertEquals(7, items.size());

        assertEquals("true", items.get(0).get("result"), "List<String> 与 List<Integer> 运行时是同一个类");
        String fieldResult = String.valueOf(items.get(1).get("result"));
        assertTrue(fieldResult.contains("java.util.List<java.lang.String>"), "getGenericType 应保留 Signature 泛型信息");
        assertEquals("java.lang.Number", items.get(2).get("result"), "有界类型参数擦除到第一个上界");
        assertTrue(String.valueOf(items.get(3).get("result")).contains("ClassCastException"), "反射写入错误类型应在取值时抛 CCE");
        String bridge = String.valueOf(items.get(4).get("result"));
        assertTrue(bridge.contains("compareTo(Object) [bridge]"), "编译器应生成桥方法");
        assertTrue(bridge.contains("compareTo(StringBox)"), "子类真实方法仍在");
        String interfaces = String.valueOf(items.get(5).get("result"));
        assertTrue(interfaces.contains("java.lang.Comparable<") && interfaces.contains("StringBox"),
                "getGenericInterfaces 应保留泛型实参，实际：" + interfaces);
        assertTrue(String.valueOf(items.get(6).get("result")).contains("ArrayStoreException"), "数组协变会在运行时抛 ArrayStoreException");
    }
}
