package com.example.javalab.demo.tx;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 记录一次事务演示中真实发生的步骤与事务回调（提交 / 回滚）。
 */
@Component
public class TxEventRecorder {

    private final List<String> events = Collections.synchronizedList(new ArrayList<String>());

    public void reset() {
        events.clear();
    }

    public void log(String event) {
        events.add(event);
    }

    public List<String> snapshot() {
        synchronized (events) {
            return new ArrayList<String>(events);
        }
    }
}
