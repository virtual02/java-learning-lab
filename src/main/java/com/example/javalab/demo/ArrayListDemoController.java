package com.example.javalab.demo;

import com.example.javalab.wheel.MiniArrayList;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demos/arraylist")
public class ArrayListDemoController {

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody(required = false) Map<String, Object> req) {
        int adds = DemoSupport.clamp(req == null ? null : req.get("adds"), 25, 1, 64);

        MiniArrayList<Integer> list = new MiniArrayList<Integer>(0);
        for (int i = 1; i <= adds; i++) {
            list.add(i);
        }

        List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
        for (int[] ev : list.getGrowEvents()) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("atSize", ev[0]);
            m.put("from", ev[1]);
            m.put("to", ev[2]);
            events.add(m);
        }

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("adds", adds);
        res.put("finalSize", list.size());
        res.put("finalCapacity", list.capacity());
        res.put("growCount", events.size());
        res.put("events", events);
        return res;
    }
}
