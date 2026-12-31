package com.example.javalab.wheel.mq;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 内存版消息代理：队列 + 失败重试 + 死信队列 + 按消息 ID 幂等去重。
 * 用同步 deliver 驱动消费循环，便于逐步观察每条消息的处理过程。
 */
public class MiniBroker {

    public static final class Message {
        public final String id;
        public final String payload;
        public int attempts;

        public Message(String id, String payload) {
            this.id = id;
            this.payload = payload;
        }
    }

    public static final class Event {
        public final int seq;
        public final String msgId;
        public final String type;
        public final String detail;

        Event(int seq, String msgId, String type, String detail) {
            this.seq = seq;
            this.msgId = msgId;
            this.type = type;
            this.detail = detail;
        }
    }

    /** 返回 true 表示消费成功（ack），false 表示失败（nack，进入重试或死信） */
    public interface Handler {
        boolean handle(Message message);
    }

    private final Deque<Message> queue = new ArrayDeque<Message>();
    private final List<Message> deadLetters = new ArrayList<Message>();
    private final Set<String> consumedIds = new HashSet<String>();
    private final Set<String> uniqueIds = new HashSet<String>();
    private final List<Event> events = new ArrayList<Event>();
    private final int maxEvents;
    private int produced;

    public MiniBroker(int maxEvents) {
        this.maxEvents = maxEvents;
    }

    public void publish(String id, String payload) {
        queue.addLast(new Message(id, payload));
        produced++;
        uniqueIds.add(id);
    }

    public int getProduced() {
        return produced;
    }

    public int getUniqueIds() {
        return uniqueIds.size();
    }

    public int getDeadLetterCount() {
        return deadLetters.size();
    }

    /**
     * 消费队列直到为空。
     *
     * @param handler  业务处理器，返回 false 表示失败
     * @param maxRetry 失败后最多重试几次（总尝试次数 = maxRetry + 1）
     * @param dedupe   是否开启幂等去重（已成功消费过的消息 ID 直接跳过）
     */
    public Map<String, Object> deliver(Handler handler, int maxRetry, boolean dedupe) {
        int success = 0;
        int retried = 0;
        int dead = 0;
        int duplicateSkipped = 0;
        Map<String, Integer> successById = new LinkedHashMap<String, Integer>();

        while (!queue.isEmpty()) {
            Message m = queue.pollFirst();
            if (dedupe && consumedIds.contains(m.id)) {
                duplicateSkipped++;
                event(m.id, "DUPLICATE", "幂等去重：跳过已消费消息，不重复执行业务");
                continue;
            }
            m.attempts++;
            boolean ok;
            try {
                ok = handler.handle(m);
            } catch (Exception e) {
                ok = false;
            }
            if (ok) {
                success++;
                consumedIds.add(m.id);
                Integer old = successById.get(m.id);
                successById.put(m.id, old == null ? 1 : old + 1);
                event(m.id, "SUCCESS", "消费成功（第 " + m.attempts + " 次尝试）");
            } else if (m.attempts <= maxRetry) {
                retried++;
                queue.addLast(m);
                event(m.id, "RETRY", "第 " + m.attempts + " 次失败，重新入队重试");
            } else {
                dead++;
                deadLetters.add(m);
                event(m.id, "DEAD", "已重试 " + maxRetry + " 次仍失败，进入死信队列");
            }
        }

        int duplicateProcessed = 0;
        for (Integer n : successById.values()) {
            duplicateProcessed += Math.max(0, n - 1);
        }

        Map<String, Object> report = new LinkedHashMap<String, Object>();
        report.put("success", success);
        report.put("duplicateProcessed", duplicateProcessed);
        report.put("duplicateSkipped", duplicateSkipped);
        report.put("retried", retried);
        report.put("deadLetters", dead);
        report.put("events", new ArrayList<Event>(events));
        return report;
    }

    private void event(String msgId, String type, String detail) {
        if (events.size() < maxEvents) {
            events.add(new Event(events.size() + 1, msgId, type, detail));
        }
    }
}
