package com.example.javalab.demo.tx;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import java.io.IOException;

/**
 * 事务演示的外层服务：每个方法对应一种真实的 @Transactional 场景。
 */
@Service
public class TxDemoService {

    private final JdbcTemplate jdbc;
    private final TxInnerService inner;
    private final TxEventRecorder recorder;

    public TxDemoService(JdbcTemplate jdbc, TxInnerService inner, TxEventRecorder recorder) {
        this.jdbc = jdbc;
        this.inner = inner;
        this.recorder = recorder;
    }

    @PostConstruct
    public void init() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS tx_account ("
                + "id BIGINT AUTO_INCREMENT PRIMARY KEY, name VARCHAR(64) NOT NULL)");
    }

    /** 场景一：抛出 RuntimeException → 默认回滚 */
    @Transactional
    public void requiredRollback() {
        insert("A-required");
        recorder.log("准备抛出 RuntimeException → 默认规则：回滚");
        throw new IllegalStateException("模拟业务异常");
    }

    /** 场景二：抛出受检异常 → 默认不回滚（提交） */
    @Transactional
    public void requiredChecked() throws IOException {
        insert("A-checked");
        recorder.log("准备抛出受检异常 IOException → 默认规则：不回滚");
        throw new IOException("模拟受检异常");
    }

    /** 场景三：外层 REQUIRED 调用另一个 Bean 的 REQUIRES_NEW，内层提交后外层回滚 */
    @Transactional
    public void outerCallsRequiresNew() {
        insert("A-outer");
        inner.insertRequiresNew("B-inner");
        recorder.log("外层抛出 RuntimeException → 只回滚外层事务");
        throw new IllegalStateException("外层业务异常");
    }

    /** 场景四：外层 REQUIRED 调用内层 REQUIRED，内层正常，外层提交 → 两条都在 */
    @Transactional
    public void outerCallsRequired() {
        insert("A-outer");
        inner.insertRequired("B-inner");
        recorder.log("外层正常提交 → A、B 属于同一事务，一起提交");
    }

    /** 场景五：内层 REQUIRED 抛异常被外层 catch，外层尝试提交 → rollback-only */
    @Transactional
    public void outerCatchesRequiredException() {
        insert("A-outer");
        try {
            inner.insertRequiredThenThrow("B-inner");
        } catch (IllegalStateException e) {
            recorder.log("外层 catch 住内层异常，尝试继续提交（共享事务已被标记 rollback-only）");
        }
    }

    /** 场景六：同类内部 this 调用，不经过代理 → @Transactional 失效 */
    public void selfInvocation() {
        recorder.log("selfInvocation() 没有 @Transactional，this.requiredRollback() 不经过代理");
        this.requiredRollback();
    }

    private void insert(String name) {
        jdbc.update("INSERT INTO tx_account(name) VALUES (?)", name);
        recorder.log("INSERT " + name);
        TxSupport.recordOutcome(recorder, name);
    }
}
