package com.example.javalab.demo.tx;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring 事务演示：真实 H2 数据库 + 真实 @Transactional 代理。
 * 每个场景执行前清空表，执行后回查表里实际留下的数据。
 */
@RestController
@RequestMapping("/api/demos/tx")
public class TxDemoController {

    private final TxDemoService txService;
    private final JdbcTemplate jdbc;
    private final TxEventRecorder recorder;

    public TxDemoController(TxDemoService txService, JdbcTemplate jdbc, TxEventRecorder recorder) {
        this.txService = txService;
        this.jdbc = jdbc;
        this.recorder = recorder;
    }

    @PostMapping("/run")
    public Map<String, Object> run(@RequestBody(required = false) Map<String, Object> req) {
        String scenario = req == null || req.get("scenario") == null
                ? "rollback" : String.valueOf(req.get("scenario"));

        recorder.reset();
        jdbc.update("DELETE FROM tx_account");

        String error = null;
        String errorType = null;
        try {
            switch (scenario) {
                case "checked":
                    txService.requiredChecked();
                    break;
                case "requiresNew":
                    txService.outerCallsRequiresNew();
                    break;
                case "requiredJoin":
                    txService.outerCallsRequired();
                    break;
                case "rollbackOnly":
                    txService.outerCatchesRequiredException();
                    break;
                case "selfInvocation":
                    txService.selfInvocation();
                    break;
                case "rollback":
                default:
                    scenario = "rollback";
                    txService.requiredRollback();
                    break;
            }
        } catch (Throwable t) {
            errorType = t.getClass().getSimpleName();
            error = t.getMessage();
        }

        List<String> rows = jdbc.queryForList("SELECT name FROM tx_account ORDER BY id", String.class);

        Map<String, Object> res = new LinkedHashMap<String, Object>();
        res.put("scenario", scenario);
        res.put("title", title(scenario));
        res.put("steps", recorder.snapshot());
        res.put("rows", rows);
        res.put("rowCount", rows.size());
        res.put("error", error);
        res.put("errorType", errorType);
        res.put("conclusion", conclusion(scenario));
        return res;
    }

    private static String title(String scenario) {
        switch (scenario) {
            case "checked":
                return "抛出受检异常 IOException：默认不回滚";
            case "requiresNew":
                return "REQUIRES_NEW：外层回滚，内层提交保留";
            case "requiredJoin":
                return "REQUIRED 加入外层事务：一起提交";
            case "rollbackOnly":
                return "内层 REQUIRED 抛异常被 catch：UnexpectedRollbackException";
            case "selfInvocation":
                return "同类 this 调用：@Transactional 失效";
            case "rollback":
            default:
                return "抛出 RuntimeException：默认回滚";
        }
    }

    private static String conclusion(String scenario) {
        switch (scenario) {
            case "checked":
                return "表里留下了 A-checked：@Transactional 默认只对 RuntimeException / Error 回滚，受检异常会提交；需要回滚必须配 rollbackFor = Exception.class。";
            case "requiresNew":
                return "表里只剩 B-inner：REQUIRES_NEW 挂起外层、新建独立事务并已提交，外层回滚不影响它；若改成 REQUIRED 加入外层，则 A、B 会一起回滚。";
            case "requiredJoin":
                return "A-outer 和 B-inner 都在：内层 REQUIRED 加入外层同一个事务，外层提交时两条一起提交。";
            case "rollbackOnly":
                return "表是空的且抛出 UnexpectedRollbackException：内层 REQUIRED 抛异常时已把共享事务标记 rollback-only，外层 catch 后仍无法提交，最终整体回滚。";
            case "selfInvocation":
                return "表里留下了 A-required：this.requiredRollback() 不经过代理，@Transactional 完全没有生效，每条 SQL 自动提交；应拆到另一个 Bean、注入自身代理或改用 TransactionTemplate。";
            case "rollback":
            default:
                return "表是空的：抛出 RuntimeException 触发回滚，A-required 被撤销。";
        }
    }
}
