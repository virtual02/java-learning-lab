package com.example.javalab.demo;

import com.example.javalab.wheel.ratelimit.FixedWindowLimiter;
import com.example.javalab.wheel.ratelimit.SlidingWindowLimiter;
import com.example.javalab.wheel.ratelimit.TokenBucket;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 限流算法模拟：用真实限流器类按固定间隔发请求，记录每次是否放行以及算法内部状态。
 */
@RestController
@RequestMapping("/api/demos/ratelimit")
public class RateLimitController {

    @PostMapping("/simulate")
    public Map<String, Object> simulate(@RequestBody(required = false) Map<String, Object> req) {
        if (req == null) {
            req = new LinkedHashMap<String, Object>();
        }
        String algorithm = req.get("algorithm") == null ? "token" : String.valueOf(req.get("algorithm"));
        int rate = DemoSupport.clamp(req.get("rate"), 10, 1, 50);
        int capacity = DemoSupport.clamp(req.get("capacity"), 5, 1, 20);
        int durationMs = DemoSupport.clamp(req.get("durationMs"), 2000, 200, 5000);
        int intervalMs = DemoSupport.clamp(req.get("intervalMs"), 50, 10, 500);

        TokenBucket tokenBucket = new TokenBucket(capacity, rate, 0);
        SlidingWindowLimiter sliding = new SlidingWindowLimiter(rate, 1000);
        FixedWindowLimiter fixed = new FixedWindowLimiter(rate, 1000);

        List<Map<String, Object>> series = new ArrayList<Map<String, Object>>();
        int allowed = 0;
        double maxState = 0;
        for (int t = 0; t < durationMs; t += intervalMs) {
            boolean ok;
            double state;
            if ("sliding".equals(algorithm)) {
                ok = sliding.tryAcquire(t);
                state = sliding.state(t);
            } else if ("fixed".equals(algorithm)) {
                ok = fixed.tryAcquire(t);
                state = fixed.state(t);
            } else {
                ok = tokenBucket.tryAcquire(t);
                state = tokenBucket.state(t);
            }
            if (ok) {
                allowed++;
            }
            if (state > maxState) {
                maxState = state;
            }
            Map<String, Object> point = new LinkedHashMap<String, Object>();
            point.put("t", t);
            point.put("allowed", ok);
            point.put("state", state);
            series.add(point);
        }

        Map<String, Object> summary = new LinkedHashMap<String, Object>();
        summary.put("total", series.size());
        summary.put("allowed", allowed);
        summary.put("denied", series.size() - allowed);

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("algorithm", algorithm);
        res.put("series", series);
        res.put("summary", summary);
        res.put("maxState", Math.ceil(maxState));
        res.put("config", new LinkedHashMap<String, Object>() {{
            put("rate", rate);
            put("capacity", capacity);
            put("durationMs", durationMs);
            put("intervalMs", intervalMs);
        }});
        return res;
    }
}
