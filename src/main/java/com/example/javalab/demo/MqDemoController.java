package com.example.javalab.demo;

import com.example.javalab.wheel.mq.MiniBroker;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MQ 演示：同一批消息在“无重试 / 重试 / 重试 + 幂等”三种消费策略下的真实处理结果对比。
 */
@RestController
@RequestMapping("/api/demos/mq")
public class MqDemoController {

    private static final String[] NORMAL = {
            "order-1001", "order-1002", "order-1003", "order-1004", "order-1005", "order-1006"
    };

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody(required = false) Map<String, Object> req) {
        List<Map<String, Object>> modes = new ArrayList<Map<String, Object>>();
        modes.add(runMode("无重试、无幂等（最多一次）",
                "失败的消息直接进死信，重复消息照常处理", 0, false));
        modes.add(runMode("重试 3 次、无幂等（至少一次）",
                "失败消息重新入队：flaky 第 2 次成功，毒消息 4 次后进死信；重复消息仍被处理两次", 3, false));
        modes.add(runMode("重试 3 次 + 幂等去重",
                "消费前检查消息 ID：重复消息直接跳过，失败仍会重试，毒消息进死信", 3, true));

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("produced", 10);
        res.put("uniqueIds", 8);
        res.put("modes", modes);
        res.put("conclusion", "同一批 10 条消息（6 条正常 + 2 条重复 + 1 条偶发失败 + 1 条毒消息）：不重试会丢消息；只重试不幂等会把重复消息处理两次；重试 + 幂等去重后业务恰好成功 7 次（6 条正常 + flaky 一次），毒消息进入死信等待人工处理。");
        return res;
    }

    private Map<String, Object> runMode(String name, String desc, int maxRetry, boolean dedupe) {
        MiniBroker broker = new MiniBroker(80);
        for (String id : NORMAL) {
            broker.publish(id, "normal");
        }
        broker.publish("order-1001", "normal"); // 重复消息
        broker.publish("order-1002", "normal"); // 重复消息
        broker.publish("order-2001", "flaky");  // 第一次失败，第二次成功
        broker.publish("order-9001", "poison"); // 永远失败

        Map<String, Object> report = broker.deliver(new MiniBroker.Handler() {
            @Override
            public boolean handle(MiniBroker.Message m) {
                if ("poison".equals(m.payload)) {
                    return false;
                }
                if ("flaky".equals(m.payload)) {
                    return m.attempts >= 2;
                }
                return true;
            }
        }, maxRetry, dedupe);

        Map<String, Object> mode = new LinkedHashMap<String, Object>();
        mode.put("name", name);
        mode.put("desc", desc);
        mode.put("produced", broker.getProduced());
        mode.put("uniqueIds", broker.getUniqueIds());
        mode.putAll(report);
        return mode;
    }
}
