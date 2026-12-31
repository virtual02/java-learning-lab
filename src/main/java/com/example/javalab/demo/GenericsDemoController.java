package com.example.javalab.demo;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 泛型演示：所有结果都来自当前 JVM 的真实反射与运行结果，不是写死的答案。
 */
@RestController
@RequestMapping("/api/demos/generics")
public class GenericsDemoController {

    static class Holder {
        List<String> names;
        Map<String, Integer> scores;
    }

    static class NumBox<T extends Number> {
        T value;
    }

    static class StringBox implements Comparable<StringBox> {
        private final String value;

        StringBox(String value) {
            this.value = value;
        }

        @Override
        public int compareTo(StringBox other) {
            return this.value.compareTo(other.value);
        }
    }

    @PostMapping("/run")
    public Map<String, Object> run() {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();

        // 1. 两个不同泛型实参的集合，运行时是同一个类
        List<String> a = new ArrayList<String>();
        List<Integer> b = new ArrayList<Integer>();
        items.add(item(
                "new ArrayList<String>().getClass() == new ArrayList<Integer>().getClass()",
                String.valueOf(a.getClass() == b.getClass()),
                "泛型在编译后被擦除，a 和 b 的运行时类型都是 " + a.getClass().getName() + "，getClass() 返回同一个 Class 对象。"));

        // 2. 字段上的泛型：getType() 是擦除后的类型，getGenericType() 能读到 Signature
        try {
            Field names = Holder.class.getDeclaredField("names");
            items.add(item(
                    "Holder.names: getType() 与 getGenericType()",
                    names.getType().getName() + "  |  " + names.getGenericType().getTypeName(),
                    "getType() 看到擦除后的 List；getGenericType() 返回 ParameterizedType，说明泛型实参保留在 class 文件的 Signature 属性中。"));
        } catch (NoSuchFieldException e) {
            items.add(item("Holder.names", "反射失败：" + e.getMessage(), "字段不存在"));
        }

        // 3. 有界类型参数擦除到第一个上界
        try {
            Field value = NumBox.class.getDeclaredField("value");
            items.add(item(
                    "class NumBox<T extends Number> { T value; } 的字段类型",
                    value.getType().getName(),
                    "无界类型参数擦除为 Object，有界类型参数擦除为它的第一个上界 Number。"));
        } catch (NoSuchFieldException e) {
            items.add(item("NumBox.value", "反射失败：" + e.getMessage(), "字段不存在"));
        }

        // 4. 反射绕过编译期检查，运行时取出才抛 ClassCastException
        String polluted;
        try {
            List<String> list = new ArrayList<String>();
            Method add = List.class.getMethod("add", Object.class);
            add.invoke(list, Integer.valueOf(123));
            String first = list.get(0);
            polluted = "没有异常：" + first;
        } catch (ClassCastException e) {
            polluted = "运行时抛 ClassCastException：" + e.getMessage();
        } catch (Exception e) {
            polluted = "反射失败：" + e;
        }
        items.add(item(
                "反射 add.invoke(list, 123) 往 List<String> 里塞 Integer，再 String s = list.get(0)",
                polluted,
                "编译器只在取值处插入 checkcast 指令，运行时才检查；这就是堆污染（heap pollution），原始类型混用也会触发。"));
        // 5. 桥方法：StringBox 实现了 Comparable<StringBox>
        StringBuilder methods = new StringBuilder();
        for (Method m : StringBox.class.getDeclaredMethods()) {
            if (!"compareTo".equals(m.getName())) {
                continue;
            }
            if (methods.length() > 0) {
                methods.append("  |  ");
            }
            methods.append("compareTo(").append(m.getParameterTypes()[0].getSimpleName()).append(")");
            if (m.isBridge()) {
                methods.append(" [bridge]");
            }
        }
        items.add(item(
                "StringBox.class.getDeclaredMethods() 中的 compareTo",
                methods.toString(),
                "接口 Comparable<T> 擦除后是 compareTo(Object)，子类写的是 compareTo(StringBox)，编译器补了一个桥方法 compareTo(Object) 做适配。"));
        items.add(item(
                "StringBox.class.getGenericInterfaces()",
                StringBox.class.getGenericInterfaces()[0].getTypeName(),
                "接口上的泛型实参同样保留在 Signature 中，所以运行时能读出 Comparable<StringBox>。"));
        // 6. 对比数组协变：能编译通过，但运行时才抛 ArrayStoreException
        String arrayResult;
        try {
            Object[] arr = new String[1];
            arr[0] = Integer.valueOf(123);
            arrayResult = "没有异常";
        } catch (ArrayStoreException e) {
            arrayResult = "运行时抛 ArrayStoreException（数组协变，类型错误被推迟到运行期）";
        }
        items.add(item(
                "Object[] arr = new String[1]; arr[0] = 123;",
                arrayResult,
                "数组是协变的，编译能通过但运行时检查元素真实类型；泛型是不变的，List<Object> list = new ArrayList<String>() 在编译期就被拒绝，把错误提前到编译期。"));

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("items", items);
        return res;
    }

    private static Map<String, Object> item(String code, String result, String explain) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("code", code);
        m.put("result", result);
        m.put("explain", explain);
        return m;
    }
}
