package com.example.javalab.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 内容完整性守门测试：保证 16 个知识点都达到“加深后”的最低标准，
 * 后续删改内容如果导致某个知识点变薄，CI 会直接失败。
 */
class ContentIntegrityTest {

    private static JsonNode root;
    private static final List<String> POINT_IDS = new ArrayList<String>();

    @BeforeAll
    static void load() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream in = new ClassPathResource("learning/content.json").getInputStream()) {
            root = mapper.readTree(in);
        }
        for (JsonNode ph : root.get("phases")) {
            for (JsonNode pt : ph.get("points")) {
                POINT_IDS.add(pt.get("id").asText());
            }
        }
    }

    @Test
    void catalogHasFourPhasesAndSixteenPoints() {
        assertEquals(4, root.get("phases").size());
        assertEquals(16, POINT_IDS.size(), "应有 16 个知识点");
        assertEquals(16, root.get("points").size(), "points 字典数量应与目录一致");
        assertEquals(new HashSet<String>(POINT_IDS), new HashSet<String>(Arrays.asList(
                "string-pool", "equals-hashcode", "generics", "arraylist", "hashmap",
                "concurrenthashmap", "counter", "aqs", "threadpool", "jvm-memory",
                "mysql-index", "spring-tx", "ioc-circular", "ratelimit", "redis", "mq")));
    }

    @Test
    void catalogEntriesMatchPointDetails() {
        for (JsonNode ph : root.get("phases")) {
            for (JsonNode item : ph.get("points")) {
                String id = item.get("id").asText();
                JsonNode point = root.get("points").get(id);
                assertNotNull(point, "目录中的 " + id + " 缺少详情");
                assertEquals(item.get("title").asText(), point.get("title").asText());
                assertEquals(item.get("tagline").asText(), point.get("tagline").asText());
                assertEquals(ph.get("title").asText(), point.get("phase").asText());
            }
        }
    }

    @Test
    void everyPointIsDeepEnough() {
        for (String id : POINT_IDS) {
            JsonNode p = root.get("points").get(id);

            String concept = p.path("concept").asText();
            assertTrue(concept.length() >= 800, id + " 的 concept 过短：" + concept.length());
            assertTrue(p.path("deep").size() >= 2, id + " 的深入理解至少 2 段");
            assertTrue(p.path("pitfalls").size() >= 3, id + " 的常见误区至少 3 条");
            assertTrue(p.path("points").size() >= 5, id + " 的关键结论至少 5 条");
            assertTrue(p.path("code").asText().length() >= 80, id + " 缺少核心代码");
            assertTrue(p.path("interview").size() >= 5, id + " 的面试追问至少 5 个");
            assertTrue(p.path("quiz").size() >= 3, id + " 的自测题至少 3 道");
        }
    }

    @Test
    void deepSectionsAndInterviewAnswersAreNonTrivial() {
        for (String id : POINT_IDS) {
            JsonNode p = root.get("points").get(id);
            for (JsonNode d : p.get("deep")) {
                assertFalse(d.path("title").asText().trim().isEmpty(), id + " 深入理解缺少标题");
                assertTrue(d.path("body").asText().length() >= 150,
                        id + " 的深入理解段落过短：" + d.path("title").asText());
            }
            for (JsonNode qa : p.get("interview")) {
                assertFalse(qa.path("q").asText().trim().isEmpty(), id + " 面试题缺少问题");
                assertTrue(qa.path("a").asText().length() >= 60, id + " 的回答过短：" + qa.path("q").asText());
            }
            for (JsonNode pitfall : p.get("pitfalls")) {
                assertTrue(pitfall.asText().length() >= 15, id + " 的误区描述过短：" + pitfall.asText());
            }
        }
    }

    @Test
    void quizQuestionsAreWellFormed() {
        for (String id : POINT_IDS) {
            JsonNode p = root.get("points").get(id);
            Iterator<JsonNode> it = p.get("quiz").elements();
            while (it.hasNext()) {
                JsonNode q = it.next();
                String question = q.path("q").asText();
                assertEquals(4, q.path("options").size(), id + " 的题目应有 4 个选项：" + question);
                int answer = q.path("answer").asInt(-1);
                assertTrue(answer >= 0 && answer < 4, id + " 的答案下标非法：" + question);
                assertFalse(q.path("explain").asText().trim().isEmpty(), id + " 的题目缺少解析：" + question);
                Set<String> options = new HashSet<String>();
                for (JsonNode o : q.get("options")) {
                    options.add(o.asText());
                }
                assertEquals(4, options.size(), id + " 的选项存在重复：" + question);
            }
        }
    }

    @Test
    void demoKeysAreCompleteAndUnique() {
        Set<String> demoKeys = new HashSet<String>();
        for (String id : POINT_IDS) {
            JsonNode key = root.get("points").get(id).get("demoKey");
            if (key != null && !key.isNull()) {
                demoKeys.add(key.asText());
            }
        }
        assertEquals(new HashSet<String>(Arrays.asList(
                "string", "generics", "arraylist", "hashmap", "chm", "counter", "aqs", "pool",
                "jvm", "index", "tx", "ioc", "ratelimit", "redis", "mq"
        )), demoKeys, "15 个实时演示应一一对应，equals-hashcode 无演示");
    }

    @Test
    void totalContentVolumeMeetsThreshold() {
        int total = 0;
        int interviews = 0;
        int quizzes = 0;
        for (String id : POINT_IDS) {
            JsonNode p = root.get("points").get(id);
            total += p.path("concept").asText().length() + p.path("code").asText().length();
            for (JsonNode d : p.get("deep")) {
                total += d.path("body").asText().length();
            }
            interviews += p.path("interview").size();
            quizzes += p.path("quiz").size();
        }
        assertTrue(total >= 48_000, "全部正文（概念 + 深入 + 代码）应不少于 4.8 万字，实际 " + total);
        assertTrue(interviews >= 95, "面试题总数应不少于 95，实际 " + interviews);
        assertTrue(quizzes >= 45, "自测题总数应不少于 45，实际 " + quizzes);
    }
}
