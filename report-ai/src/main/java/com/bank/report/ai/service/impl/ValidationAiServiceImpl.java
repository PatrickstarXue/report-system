package com.bank.report.ai.service.impl;

import com.bank.report.common.constant.AiQueryConstants;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.ValidationAiService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;

/**
 * 校验失败归因。
 *
 * 未通过明细按「规则」聚合（每条规则给出条数、字段、错误说明、样例值），
 * 一是控制提示词长度，二是让模型看到的是「问题分布」而不是流水账。
 */
@Slf4j
@Service
public class ValidationAiServiceImpl implements ValidationAiService {

    private static final String SCENE = "validation";
    /** 单条规则最多带几条样例，避免提示词爆炸 */
    private static final int SAMPLE_LIMIT = 3;
    private static final int RULE_LIMIT = 40;

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SceneSupport support;

    @Override
    public List<Map<String, Object>> options() {
        return jdbcTemplate.queryForList(
                "SELECT r.MODEL_ID AS MODEL_ID, m.MODEL_NAME AS MODEL_NAME, r.PERIOD AS PERIOD,"
                        + " COUNT(*) AS FAIL_COUNT,"
                        + " SUM(CASE WHEN r.ERROR_LEVEL = 'ERROR' THEN 1 ELSE 0 END) AS ERROR_COUNT"
                        + " FROM " + AiQueryConstants.T_VALIDATION_RESULT + " r"
                        + " LEFT JOIN " + AiQueryConstants.T_META_MODEL + " m ON m.ID = r.MODEL_ID"
                        + " WHERE r.DELETED = 0 AND r.PERIOD IS NOT NULL"
                        + " GROUP BY r.MODEL_ID, m.MODEL_NAME, r.PERIOD"
                        + " ORDER BY r.PERIOD DESC, FAIL_COUNT DESC");
    }

    @Override
    public SceneResultVO latest(String modelId, String period) {
        String bizId = bizId(modelId, period);
        List<Map<String, Object>> rules = loadRuleGroups(modelId, period);
        String summary = summary(modelId, period, rules);
        return support.fromCache(SCENE, bizId, summary, rules);
    }

    @Override
    public SceneResultVO analyze(String modelId, String period) {
        String bizId = bizId(modelId, period);
        List<Map<String, Object>> rules = loadRuleGroups(modelId, period);
        String summary = summary(modelId, period, rules);
        if (rules.isEmpty()) {
            SceneResultVO vo = new SceneResultVO();
            vo.setScene(SCENE);
            vo.setBizId(bizId);
            vo.setSummary(summary);
            vo.setErrorMessage("该报表本期没有校验未通过记录，无需归因");
            return vo;
        }

        Map<String, Object> vars = new HashMap<>();
        vars.put("modelName", modelName(modelId));
        vars.put("period", period);
        vars.put("failures", renderFailures(rules));
        return support.run(SCENE, bizId, vars, summary, rules);
    }

    // ==================== 内部 ====================

    private String bizId(String modelId, String period) {
        return modelId + "|" + period;
    }

    private String modelName(String modelId) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT MODEL_NAME FROM " + AiQueryConstants.T_META_MODEL + " WHERE ID = ?", modelId);
        if (list.isEmpty()) return modelId;
        Object name = list.get(0).get("MODEL_NAME");
        return name == null ? modelId : String.valueOf(name);
    }

    /** 按规则聚合未通过明细 */
    private List<Map<String, Object>> loadRuleGroups(String modelId, String period) {
        List<Map<String, Object>> groups = jdbcTemplate.queryForList(
                "SELECT RULE_CODE, MAX(RULE_NAME) AS RULE_NAME, MAX(RULE_LEVEL) AS RULE_LEVEL,"
                        + " MAX(ERROR_LEVEL) AS ERROR_LEVEL, MAX(ERROR_MSG) AS ERROR_MSG,"
                        + " MAX(SUGGESTION) AS SUGGESTION, MAX(FIELD_CODE) AS FIELD_CODE,"
                        + " COUNT(*) AS FAIL_COUNT"
                        + " FROM " + AiQueryConstants.T_VALIDATION_RESULT
                        + " WHERE DELETED = 0 AND MODEL_ID = ? AND PERIOD = ?"
                        + " GROUP BY RULE_CODE"
                        + " ORDER BY COUNT(*) DESC", modelId, period);
        if (groups.size() > RULE_LIMIT) groups = groups.subList(0, RULE_LIMIT);

        for (Map<String, Object> g : groups) {
            Object code = g.get("RULE_CODE");
            g.put("SAMPLES", code == null ? Collections.emptyList() : jdbcTemplate.queryForList(
                    "SELECT ROW_NO, FIELD_CODE, FIELD_VALUE, ERROR_MSG FROM " + AiQueryConstants.T_VALIDATION_RESULT
                            + " WHERE DELETED = 0 AND MODEL_ID = ? AND PERIOD = ? AND RULE_CODE = ?"
                            + " ORDER BY ROW_NO", modelId, period, String.valueOf(code)));
            List<Map<String, Object>> samples = (List<Map<String, Object>>) g.get("SAMPLES");
            if (samples.size() > SAMPLE_LIMIT) g.put("SAMPLES", samples.subList(0, SAMPLE_LIMIT));
        }
        return groups;
    }

    private String summary(String modelId, String period, List<Map<String, Object>> rules) {
        int total = 0;
        int errors = 0;
        for (Map<String, Object> g : rules) {
            total += toInt(g.get("FAIL_COUNT"));
            if ("ERROR".equals(String.valueOf(g.get("ERROR_LEVEL")))) {
                errors += toInt(g.get("FAIL_COUNT"));
            }
        }
        return modelName(modelId) + " " + period + "："
                + rules.size() + " 条规则未通过，共 " + total + " 条明细，其中错误 " + errors + " 条";
    }

    private String renderFailures(List<Map<String, Object>> rules) {
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> g : rules) {
            sb.append("- 规则 ").append(str(g.get("RULE_CODE")))
                    .append("（").append(str(g.get("RULE_NAME"))).append("，")
                    .append(str(g.get("RULE_LEVEL"))).append(" 级，")
                    .append(str(g.get("ERROR_LEVEL"))).append("）")
                    .append("：未通过 ").append(toInt(g.get("FAIL_COUNT"))).append(" 条");
            if (StringUtils.hasText(str(g.get("FIELD_CODE")))) {
                sb.append("，字段 ").append(str(g.get("FIELD_CODE")));
            }
            if (StringUtils.hasText(str(g.get("ERROR_MSG")))) {
                sb.append("，错误说明：").append(str(g.get("ERROR_MSG")));
            }
            if (StringUtils.hasText(str(g.get("SUGGESTION")))) {
                sb.append("，系统建议：").append(str(g.get("SUGGESTION")));
            }
            Object samplesObj = g.get("SAMPLES");
            if (samplesObj instanceof List) {
                List<?> samples = (List<?>) samplesObj;
                if (!samples.isEmpty()) {
                    sb.append("；样例：");
                    for (int i = 0; i < samples.size(); i++) {
                        Map<?, ?> s = (Map<?, ?>) samples.get(i);
                        if (i > 0) sb.append(" / ");
                        sb.append("行").append(str(s.get("ROW_NO")))
                                .append(" ").append(str(s.get("FIELD_CODE")))
                                .append("=").append(str(s.get("FIELD_VALUE")));
                    }
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static int toInt(Object o) {
        if (o == null) return 0;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return 0; }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
