package com.example.javalab.demo;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 联合索引教学模型：240 行确定性数据 + 联合索引 idx_name_age_city(name, age, city)。
 * 根据 WHERE 条件计算：是否命中索引、用到几列前缀、扫描行数、匹配行数、是否回表。
 */
@RestController
@RequestMapping("/api/demos/index")
public class IndexDemoController {

    private static final String[] INDEX_COLS = {"name", "age", "city"};
    private static final String[] SURNAMES = {"张", "李", "王", "赵", "陈", "刘", "杨", "黄", "周", "吴"};
    private static final String[] GIVENS = {"伟", "芳", "娜", "敏", "静", "磊", "强", "军", "洋", "勇", "艳", "杰", "娟", "涛"};
    private static final String[] CITIES = {"深圳", "广州", "杭州", "上海", "北京", "成都"};
    private static final int TOTAL = 240;

    private static class Row {
        int id;
        String name;
        int age;
        String city;
        String phone;
    }

    private final List<Row> rows = new ArrayList<Row>();

    public IndexDemoController() {
        for (int i = 0; i < TOTAL; i++) {
            Row r = new Row();
            r.id = i + 1;
            r.name = SURNAMES[i % SURNAMES.length] + GIVENS[(i / SURNAMES.length) % GIVENS.length];
            r.age = 18 + (i * 7) % 23;
            r.city = CITIES[i % CITIES.length];
            r.phone = "138" + String.format("%08d", (i * 7919L) % 100000000L);
            rows.add(r);
        }
    }

    @PostMapping("/query")
    public Map<String, Object> query(@RequestBody(required = false) Map<String, Object> req) {
        if (req == null) {
            req = new LinkedHashMap<String, Object>();
        }
        boolean selectPhone = Boolean.TRUE.equals(req.get("selectPhone"));

        Map<String, String> where = new LinkedHashMap<String, String>();
        for (String col : INDEX_COLS) {
            String v = req.get(col) == null ? null : String.valueOf(req.get(col)).trim();
            if (v != null && !v.isEmpty()) {
                where.put(col, v);
            }
        }

        // 最左前缀：从 name 开始连续命中的列
        List<String> prefix = new ArrayList<String>();
        for (String col : INDEX_COLS) {
            if (where.containsKey(col)) {
                prefix.add(col);
            } else {
                break;
            }
        }
        boolean indexUsed = !prefix.isEmpty();

        int examined = 0;
        int matched = 0;
        List<Row> matchedRows = new ArrayList<Row>();
        for (Row r : rows) {
            boolean prefixOk = true;
            for (String col : prefix) {
                if (!matchCol(r, col, where.get(col))) {
                    prefixOk = false;
                    break;
                }
            }
            boolean allOk = true;
            for (Map.Entry<String, String> e : where.entrySet()) {
                if (!matchCol(r, e.getKey(), e.getValue())) {
                    allOk = false;
                    break;
                }
            }
            if (indexUsed) {
                if (prefixOk) {
                    examined++;
                }
            } else {
                examined++;
            }
            if (allOk) {
                matched++;
                if (matchedRows.size() < 3) {
                    matchedRows.add(r);
                }
            }
        }

        boolean covering = !selectPhone;
        int backToTable = covering ? 0 : matched;

        String selectCols = selectPhone ? "id, name, age, city, phone" : "id, name, age, city";
        StringBuilder whereDesc = new StringBuilder();
        for (Map.Entry<String, String> e : where.entrySet()) {
            if (whereDesc.length() > 0) {
                whereDesc.append(" AND ");
            }
            whereDesc.append(e.getKey()).append(" = '").append(e.getValue()).append("'");
        }

        List<String> steps = new ArrayList<String>();
        steps.add("SQL：SELECT " + selectCols + " FROM users"
                + (whereDesc.length() == 0 ? "（无 WHERE 条件）" : " WHERE " + whereDesc));
        if (where.isEmpty()) {
            steps.add("没有任何过滤条件：优化器只能全表扫描 " + TOTAL + " 行");
        } else if (!indexUsed) {
            steps.add("无法使用联合索引 idx_name_age_city：WHERE 没有从最左列 name 开始（违反最左前缀），只能全表扫描");
        } else {
            steps.add("命中联合索引 idx_name_age_city 的最左前缀：" + String.join(" → ", prefix) + "（等值匹配 " + prefix.size() + " 列）");
            List<String> extra = new ArrayList<String>();
            for (String col : where.keySet()) {
                if (!prefix.contains(col)) {
                    extra.add(col);
                }
            }
            if (!extra.isEmpty()) {
                steps.add("条件 " + String.join(", ", extra) + " 不在索引前缀内，无法用于 B+ 树定位，只能在取出索引记录后再过滤");
            }
        }
        steps.add("扫描行数：" + examined + " / " + TOTAL + "，过滤后匹配 " + matched + " 行");
        if (covering) {
            steps.add("覆盖索引：查询列全部包含在二级索引中（id 为主键隐含在叶子节点），无需回表");
        } else if (matched > 0) {
            steps.add("需要回表：phone 不在索引中，需拿主键 id 回聚簇索引查询 " + matched + " 次（回表 " + backToTable + " 行）");
        } else {
            steps.add("没有行命中，无需回表");
        }
        steps.add("返回结果：" + matched + " 行");

        List<Map<String, Object>> sample = new ArrayList<Map<String, Object>>();
        for (Row r : matchedRows) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("id", r.id);
            m.put("name", r.name);
            m.put("age", r.age);
            m.put("city", r.city);
            m.put("phone", selectPhone ? r.phone : "（未查询）");
            sample.add(m);
        }

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("indexUsed", indexUsed);
        res.put("prefix", prefix);
        res.put("rowsTotal", TOTAL);
        res.put("rowsExamined", examined);
        res.put("matched", matched);
        res.put("backToTable", backToTable);
        res.put("covering", covering);
        res.put("selectPhone", selectPhone);
        res.put("steps", steps);
        res.put("sample", sample);
        return res;
    }

    private boolean matchCol(Row r, String col, String value) {
        if ("name".equals(col)) {
            return r.name.equals(value);
        }
        if ("age".equals(col)) {
            return String.valueOf(r.age).equals(value);
        }
        if ("city".equals(col)) {
            return r.city.equals(value);
        }
        return false;
    }
}
