package com.example.javalab.demo;

import com.example.javalab.wheel.MiniHashMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demos/hashmap")
public class HashMapDemoController {

    @SuppressWarnings("unchecked")
    @PostMapping("/put")
    public Map<String, Object> put(@RequestBody Map<String, Object> req) {
        int cap = DemoSupport.clamp(req.get("initialCapacity"), 8, 1, 32);
        Object rawOps = req.get("ops");
        List<Map<String, Object>> ops = rawOps instanceof List ? (List<Map<String, Object>>) rawOps : null;

        MiniHashMap map = new MiniHashMap(cap);
        if (ops != null) {
            int limit = Math.min(ops.size(), 24);
            for (int i = 0; i < limit; i++) {
                Map<String, Object> op = ops.get(i);
                if (op == null) {
                    continue;
                }
                String key = String.valueOf(op.get("key"));
                String value = op.get("value") == null ? "1" : String.valueOf(op.get("value"));
                if (key == null || key.isEmpty() || "null".equals(key)) {
                    continue;
                }
                map.put(key, value);
            }
        }

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("capacity", map.capacity());
        res.put("size", map.size());
        res.put("steps", map.getSteps());
        res.put("table", map.snapshot());
        return res;
    }
}
