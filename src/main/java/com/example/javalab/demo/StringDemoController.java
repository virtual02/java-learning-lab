package com.example.javalab.demo;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 实时演示：每次请求都在当前 JVM 里真正执行一遍表达式，返回真实的布尔结果。
 */
@RestController
@RequestMapping("/api/demos/string")
public class StringDemoController {

    @PostMapping("/run")
    public Map<String, Object> run() {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();

        String s1 = "java";
        String s2 = "java";
        add(items, "String s1 = \"java\", s2 = \"java\";  s1 == s2", s1 == s2,
                "两个字面量都指向常量池里的同一个对象，地址相同");

        String s3 = new String("java");
        add(items, "new String(\"java\") == \"java\"", s3 == s1,
                "new 一定在堆上新建对象，与常量池中的字面量不是同一个对象");

        add(items, "new String(\"java\").equals(\"java\")", new String("java").equals(s1),
                "equals 比较字符内容，String 重写了 equals");

        add(items, "new String(\"java\").intern() == \"java\"", new String("java").intern() == s1,
                "intern() 返回常量池中该字符串的引用，与字面量指向同一对象");

        String s4 = "ja" + "va";
        add(items, "String s4 = \"ja\" + \"va\";  s4 == s1", s4 == s1,
                "两个都是编译期常量，拼接在编译期完成，结果直接进常量池");

        String a = "ja";
        String s5 = a + "va";
        add(items, "String a = \"ja\";  String s5 = a + \"va\";  s5 == s1", s5 == s1,
                "a 不是编译期常量，运行期用 StringBuilder 拼接产生新对象");

        String s6 = new String("ja") + "va";
        add(items, "new String(\"ja\") + \"va\" == s1", s6 == s1,
                "new String 已经是运行期对象，拼接后仍是堆上的新对象");

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("items", items);
        return res;
    }

    private void add(List<Map<String, Object>> items, String code, boolean result, String explain) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("code", code);
        m.put("result", result);
        m.put("explain", explain);
        items.add(m);
    }
}
