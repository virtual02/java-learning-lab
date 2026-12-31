package com.example.javalab.demo;

import com.example.javalab.wheel.mq.MiniBroker;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * MQ 演示测试：验证无重试、重试、重试 + 幂等三种策略的真实处理结果。
 */
class MqDemoControllerTest {

    @Test
    @SuppressWarnings("unchecked")
    void threeStrategiesShowRetryAndIdempotency() {
        Map<String, Object> res = new MqDemoController().run(null);
        List<Map<String, Object>> modes = (List<Map<String, Object>>) res.get("modes");
        assertEquals(3, modes.size());

        Map<String, Object> noRetry = modes.get(0);
        assertEquals(8, ((Number) noRetry.get("success")).intValue(), "6 条正常 + 2 条重复被处理，flaky 与毒消息失败");
        assertEquals(2, ((Number) noRetry.get("duplicateProcessed")).intValue());
        assertEquals(0, ((Number) noRetry.get("retried")).intValue());
        assertEquals(2, ((Number) noRetry.get("deadLetters")).intValue());

        Map<String, Object> retry = modes.get(1);
        assertEquals(9, ((Number) retry.get("success")).intValue(), "flaky 重试后成功，重复消息仍被处理两次");
        assertEquals(2, ((Number) retry.get("duplicateProcessed")).intValue());
        assertEquals(4, ((Number) retry.get("retried")).intValue(), "flaky 重试 1 次 + 毒消息重试 3 次");
        assertEquals(1, ((Number) retry.get("deadLetters")).intValue());

        Map<String, Object> retryDedupe = modes.get(2);
        assertEquals(7, ((Number) retryDedupe.get("success")).intValue(), "幂等后业务恰好成功 7 次");
        assertEquals(0, ((Number) retryDedupe.get("duplicateProcessed")).intValue());
        assertEquals(2, ((Number) retryDedupe.get("duplicateSkipped")).intValue());
        assertEquals(4, ((Number) retryDedupe.get("retried")).intValue());
        assertEquals(1, ((Number) retryDedupe.get("deadLetters")).intValue());
    }

    @Test
    void brokerMovesPoisonMessageToDeadLetterAfterMaxRetry() {
        MiniBroker broker = new MiniBroker(20);
        broker.publish("m-1", "poison");
        Map<String, Object> report = broker.deliver(new MiniBroker.Handler() {
            @Override
            public boolean handle(MiniBroker.Message message) {
                return false;
            }
        }, 2, false);
        assertEquals(1, broker.getDeadLetterCount(), "重试 2 次后仍失败应进入死信队列");
        assertEquals(2, ((Number) report.get("retried")).intValue());
        assertEquals(3, ((List<?>) report.get("events")).size(), "共 3 次尝试：2 次重试 + 1 次死信");
    }

    @Test
    void dedupeSkipsAlreadyConsumedMessage() {
        MiniBroker broker = new MiniBroker(20);
        broker.publish("same-id", "normal");
        broker.publish("same-id", "normal");
        Map<String, Object> report = broker.deliver(new MiniBroker.Handler() {
            @Override
            public boolean handle(MiniBroker.Message message) {
                return true;
            }
        }, 0, true);
        assertEquals(1, ((Number) report.get("success")).intValue(), "相同消息 ID 只处理一次");
        assertEquals(1, ((Number) report.get("duplicateSkipped")).intValue());
        assertEquals(0, ((Number) report.get("duplicateProcessed")).intValue());
    }
}
