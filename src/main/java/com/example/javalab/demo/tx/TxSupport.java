package com.example.javalab.demo.tx;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 通过 Spring 的 TransactionSynchronization 回调记录事务的真实结局（提交 / 回滚），
 * 没有事务上下文时记录“自动提交”。
 */
final class TxSupport {

    private TxSupport() {
    }

    static void recordOutcome(final TxEventRecorder recorder, final String tag) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            recorder.log(tag + "：无事务上下文（自动提交，异常也会落库）");
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                String text;
                if (status == STATUS_COMMITTED) {
                    text = "COMMITTED 已提交";
                } else if (status == STATUS_ROLLED_BACK) {
                    text = "ROLLED_BACK 已回滚";
                } else {
                    text = "UNKNOWN(" + status + ")";
                }
                recorder.log(tag + " 事务结束 → " + text);
            }
        });
    }
}
