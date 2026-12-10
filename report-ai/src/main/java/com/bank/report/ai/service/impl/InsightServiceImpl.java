package com.bank.report.ai.service.impl;

import com.bank.report.ai.client.ChatResult;
import com.bank.report.ai.service.InsightService;
import com.bank.report.ai.util.IdGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.List;

@Slf4j
@Service
public class InsightServiceImpl implements InsightService {

    private static final String SELECT = "SELECT CONTENT, MODEL_NAME, PROMPT_TOKENS, COMPLETION_TOKENS,"
            + " LATENCY_MS, CREATE_BY, CREATE_TIME FROM SYS_AI_INSIGHT"
            + " WHERE SCENE = ? AND BIZ_ID = ? AND DELETED = 0";

    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    public InsightRecord find(String scene, String bizId) {
        try {
            List<InsightRecord> list = jdbcTemplate.query(SELECT, (rs, i) -> {
                InsightRecord r = new InsightRecord();
                r.scene = scene;
                r.bizId = bizId;
                r.content = rs.getString("CONTENT");
                r.model = rs.getString("MODEL_NAME");
                r.promptTokens = rs.getObject("PROMPT_TOKENS") == null ? null : rs.getInt("PROMPT_TOKENS");
                r.completionTokens = rs.getObject("COMPLETION_TOKENS") == null ? null : rs.getInt("COMPLETION_TOKENS");
                r.latencyMs = rs.getObject("LATENCY_MS") == null ? null : rs.getLong("LATENCY_MS");
                r.createBy = rs.getString("CREATE_BY");
                Timestamp ts = rs.getTimestamp("CREATE_TIME");
                r.createTime = ts == null ? null : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(ts);
                return r;
            }, scene, bizId);
            return list.isEmpty() ? null : list.get(0);
        } catch (Exception e) {
            // 缓存表异常不应阻断主流程，降级为「没有缓存」
            log.warn("读取 AI 缓存失败 scene={} bizId={} err={}", scene, bizId, e.getMessage());
            return null;
        }
    }

    @Override
    public void save(InsightRecord r) {
        if (r == null) return;
        Timestamp now = new Timestamp(System.currentTimeMillis());
        try {
            // 先软删旧记录再插入：保持「同一 scene+bizId 只有一条有效记录」，同时保留历史可追溯
            jdbcTemplate.update("UPDATE SYS_AI_INSIGHT SET DELETED = 1, UPDATE_TIME = ?"
                    + " WHERE SCENE = ? AND BIZ_ID = ? AND DELETED = 0", now, r.scene, r.bizId);
            jdbcTemplate.update("INSERT INTO SYS_AI_INSIGHT (ID, SCENE, BIZ_ID, CONTENT, MODEL_NAME,"
                            + " PROMPT_TOKENS, COMPLETION_TOKENS, LATENCY_MS, CREATE_BY, CREATE_TIME, UPDATE_TIME, DELETED)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                    IdGenerator.next(), r.scene, r.bizId, r.content, r.model,
                    r.promptTokens, r.completionTokens, r.latencyMs, r.createBy, now, now);
        } catch (Exception e) {
            log.warn("写 AI 缓存失败 scene={} bizId={} err={}", r.scene, r.bizId, e.getMessage());
        }
    }

    /** 供调用方把模型结果转成缓存记录 */
    public InsightRecord toRecord(String scene, String bizId, ChatResult result, String createBy) {
        return InsightRecord.of(scene, bizId, result, createBy);
    }
}
