package com.example.javalab.demo.tx;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 独立 Bean 的内层事务方法：外层通过注入的代理调用它们，事务注解才会生效。
 */
@Service
public class TxInnerService {

    private final JdbcTemplate jdbc;
    private final TxEventRecorder recorder;

    public TxInnerService(JdbcTemplate jdbc, TxEventRecorder recorder) {
        this.jdbc = jdbc;
        this.recorder = recorder;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertRequiresNew(String name) {
        jdbc.update("INSERT INTO tx_account(name) VALUES (?)", name);
        recorder.log("INSERT " + name + "（REQUIRES_NEW 新事务，挂起外层）");
        TxSupport.recordOutcome(recorder, name);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void insertRequired(String name) {
        jdbc.update("INSERT INTO tx_account(name) VALUES (?)", name);
        recorder.log("INSERT " + name + "（REQUIRED 加入外层事务）");
        TxSupport.recordOutcome(recorder, name);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void insertRequiredThenThrow(String name) {
        jdbc.update("INSERT INTO tx_account(name) VALUES (?)", name);
        recorder.log("INSERT " + name + "（REQUIRED 加入外层事务）");
        TxSupport.recordOutcome(recorder, name);
        throw new IllegalStateException("内层业务异常");
    }
}
