package com.example.javalab.demo;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/demos/pool")
public class ThreadPoolController {

    private final PoolDemoService poolDemoService;

    public ThreadPoolController(PoolDemoService poolDemoService) {
        this.poolDemoService = poolDemoService;
    }

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody Map<String, Object> req) {
        return poolDemoService.start(req);
    }

    @GetMapping("/{id}")
    public Map<String, Object> snapshot(@PathVariable("id") String id) {
        return poolDemoService.snapshot(id);
    }
}
