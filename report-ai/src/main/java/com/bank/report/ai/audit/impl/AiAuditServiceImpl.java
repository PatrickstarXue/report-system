package com.bank.report.ai.audit.impl;

import com.bank.report.ai.audit.AiAuditService;
import com.bank.report.ai.audit.AuditRecord;
import com.bank.report.ai.config.AiProperties;
import com.bank.report.ai.util.IdGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;

@Slf4j
@Service
public class AiAuditServiceImpl implements AiAuditService {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AiProperties properties;

    @Override
    public void record(AuditRecord r) {
        if (r == null) return;
        AiProperties.Audit audit = properties.getAudit();
        String sql = "INSERT INTO SYS_AI_AUDIT (ID, SCENE, BIZ_ID, USER_ID, USER_NAME, MODEL_NAME,"
                + " PROMPT_TOKENS, COMPLETION_TOKENS, LATENCY_MS, STATUS, ERROR_MSG,"
                + " REQUEST_SUMMARY, RESPONSE_SUMMARY, CREATE_TIME)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try {
            jdbcTemplate.update(sql,
                    IdGenerator.next(),
                    r.getScene(),
                    r.getBizId(),
                    r.getUserId(),
                    r.getUserName(),
                    r.getModel(),
                    r.getPromptTokens(),
                    r.getCompletionTokens(),
                    r.getLatencyMs(),
                    r.getStatus(),
                    truncate(r.getErrorMessage(), 500),
                    summarize(r.getRequestSummary(), audit),
                    summarize(r.getResponseSummary(), audit),
                    new Timestamp(System.currentTimeMillis()));
        } catch (Exception e) {
            // 审计失败不能影响业务返回，只记日志
            log.warn("写 AI 审计失败 scene={} err={}", r.getScene(), e.getMessage());
        }
    }

    private String summarize(String text, AiProperties.Audit audit) {
        if (text == null) return null;
        // 先脱敏再截断，避免摘要前 200 字残留手机号/证件号/邮箱
        String safe = desensitize(text);
        if (audit.isStoreContent()) return truncate(safe, 4000);
        return truncate(safe, Math.max(50, audit.getSummaryLength()));
    }

    /** 摘要脱敏：身份证/手机号/邮箱 */
    private static String desensitize(String s) {
        if (s == null) return null;
        s = s.replaceAll("(?<!\\d)\\d{17}[0-9Xx](?!\\d)", "******************");
        s = s.replaceAll("(?<!\\d)1[3-9]\\d{9}(?!\\d)", "138****0000");
        s = s.replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "***@***.com");
        return s;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
