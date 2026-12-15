package com.bank.report.ai.service.impl;

import com.bank.report.common.constant.AiQueryConstants;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.ReviewAiService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;

/**
 * 审批预审。
 *
 * AI 服务只连 DM 的 RSFITOPR，拿不到 GBase 业务明细，
 * 所以「本期与上期变化」用系统侧可观测指标衡量：
 * 产出行数、生成状态、校验未通过条数、流程进展、历史审批意见。
 * 这些正是审批人真正要看的信号，不涉及具体业务数据外泄。
 */
@Slf4j
@Service
public class ReviewAiServiceImpl implements ReviewAiService {

    private static final String SCENE = "review";

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SceneSupport support;

    @Override
    public List<Map<String, Object>> options() {
        return jdbcTemplate.queryForList(
                "SELECT g.MODEL_ID AS MODEL_ID, m.MODEL_NAME AS MODEL_NAME, g.PERIOD AS PERIOD,"
                        + " g.STATUS AS GEN_STATUS, g.ROW_CNT AS ROW_CNT"
                        + " FROM " + AiQueryConstants.T_REPORT_GENERATION + " g"
                        + " LEFT JOIN " + AiQueryConstants.T_META_MODEL + " m ON m.ID = g.MODEL_ID"
                        + " WHERE g.DELETED = 0"
                        + " ORDER BY g.PERIOD DESC, m.MODEL_NAME");
    }

    @Override
    public SceneResultVO latest(String modelId, String period) {
        Map<String, Object> detail = collect(modelId, period);
        return support.fromCache(SCENE, bizId(modelId, period), summary(modelId, period, detail), detail);
    }

    @Override
    public SceneResultVO analyze(String modelId, String period) {
        Map<String, Object> detail = collect(modelId, period);
        String summary = summary(modelId, period, detail);
        if (detail.isEmpty()) {
            SceneResultVO vo = new SceneResultVO();
            vo.setScene(SCENE);
            vo.setBizId(bizId(modelId, period));
            vo.setSummary(summary);
            vo.setErrorMessage("该报表本期没有生成记录，无法预审");
            return vo;
        }

        Map<String, Object> vars = new HashMap<>();
        vars.put("modelName", modelName(modelId));
        vars.put("period", period);
        vars.put("diff", renderDiff(detail));
        vars.put("validation", renderValidation(detail));
        return support.run(SCENE, bizId(modelId, period), vars, summary, detail);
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

    /** 汇总本期 / 上期 / 校验 / 流程 / 审批意见 */
    private Map<String, Object> collect(String modelId, String period) {
        Map<String, Object> detail = new LinkedHashMap<>();
        Map<String, Object> current = generation(modelId, period);
        if (current == null) return detail;

        detail.put("current", current);
        String prevPeriod = previousPeriod(modelId, period);
        detail.put("previousPeriod", prevPeriod);
        detail.put("previous", prevPeriod == null ? null : generation(modelId, prevPeriod));

        detail.put("currentFailCount", failCount(modelId, period));
        detail.put("previousFailCount", prevPeriod == null ? null : failCount(modelId, prevPeriod));

        Map<String, Object> instance = instance(modelId, period);
        detail.put("instance", instance);
        if (instance != null) {
            String instanceId = String.valueOf(instance.get("ID"));
            detail.put("tasks", jdbcTemplate.queryForList(
                    "SELECT NODE_NAME, ASSIGNEE_NAME, STATUS, CREATE_TIME, APPROVE_TIME"
                            + " FROM " + AiQueryConstants.T_WF_TASK + " WHERE INSTANCE_ID = ? AND DELETED = 0 ORDER BY SORT_NO",
                    instanceId));
            detail.put("opinions", jdbcTemplate.queryForList(
                    "SELECT NODE_NAME, APPROVER_NAME, RESULT, OPINION, CREATE_TIME"
                            + " FROM " + AiQueryConstants.T_WF_OPINION + " WHERE INSTANCE_ID = ? ORDER BY CREATE_TIME",
                    instanceId));
        }
        return detail;
    }

    private Map<String, Object> generation(String modelId, String period) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT STATUS, ROW_CNT, MESSAGE, VALIDATION_STATUS, START_TIME, END_TIME, COST_MS"
                        + " FROM " + AiQueryConstants.T_REPORT_GENERATION
                        + " WHERE DELETED = 0 AND MODEL_ID = ? AND PERIOD = ?"
                        + " ORDER BY CREATE_TIME DESC", modelId, period);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 该报表在当前期次之前最近的一个期次 */
    private String previousPeriod(String modelId, String period) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT MAX(PERIOD) AS PREV FROM " + AiQueryConstants.T_REPORT_GENERATION
                        + " WHERE DELETED = 0 AND MODEL_ID = ? AND PERIOD < ?", modelId, period);
        if (list.isEmpty()) return null;
        Object prev = list.get(0).get("PREV");
        return prev == null ? null : String.valueOf(prev);
    }

    private int failCount(String modelId, String period) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT COUNT(*) AS CNT FROM " + AiQueryConstants.T_VALIDATION_RESULT
                        + " WHERE DELETED = 0 AND MODEL_ID = ? AND PERIOD = ?", modelId, period);
        return list.isEmpty() ? 0 : toInt(list.get(0).get("CNT"));
    }

    private Map<String, Object> instance(String modelId, String period) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT ID, STATUS, CURRENT_NODE_CODE, START_TIME, END_TIME, INITIATOR_NAME"
                        + " FROM " + AiQueryConstants.T_WF_INSTANCE
                        + " WHERE DELETED = 0 AND BIZ_TYPE = 'REPORT_GENERATION' AND BIZ_ID = ?"
                        + " ORDER BY START_TIME DESC", modelId + "|" + period);
        return list.isEmpty() ? null : list.get(0);
    }

    private String summary(String modelId, String period, Map<String, Object> detail) {
        if (detail.isEmpty()) return modelName(modelId) + " " + period + "：无生成记录";
        Map<String, Object> cur = asMap(detail.get("current"));
        return modelName(modelId) + " " + period + "：生成状态 " + str(cur.get("STATUS"))
                + "，产出行数 " + toInt(cur.get("ROW_CNT"))
                + "，校验未通过 " + detail.get("currentFailCount") + " 条";
    }

    private String renderDiff(Map<String, Object> detail) {
        StringBuilder sb = new StringBuilder();
        Map<String, Object> cur = asMap(detail.get("current"));
        Map<String, Object> prev = asMap(detail.get("previous"));
        sb.append("本期：生成状态 ").append(str(cur.get("STATUS")))
                .append("，产出行数 ").append(toInt(cur.get("ROW_CNT")))
                .append("，校验状态 ").append(str(cur.get("VALIDATION_STATUS")));
        if (StringUtils.hasText(str(cur.get("MESSAGE")))) {
            sb.append("，说明：").append(str(cur.get("MESSAGE")));
        }
        sb.append('\n');

        Object prevPeriod = detail.get("previousPeriod");
        if (prevPeriod == null) {
            sb.append("上期：无历史生成记录（首次报送或未留痕）\n");
        } else {
            sb.append("上期（").append(prevPeriod).append("）：生成状态 ").append(str(prev.get("STATUS")))
                    .append("，产出行数 ").append(toInt(prev.get("ROW_CNT")))
                    .append("，校验状态 ").append(str(prev.get("VALIDATION_STATUS")))
                    .append('\n');
            int curRows = toInt(cur.get("ROW_CNT"));
            int prevRows = toInt(prev.get("ROW_CNT"));
            if (prevRows > 0) {
                double pct = (curRows - prevRows) * 100.0 / prevRows;
                sb.append("行数变化：").append(curRows - prevRows)
                        .append("（").append(String.format("%.1f", pct)).append("%）\n");
            } else {
                sb.append("行数变化：上期为 0，无法计算比例\n");
            }
        }
        return sb.toString();
    }

    private String renderValidation(Map<String, Object> detail) {
        StringBuilder sb = new StringBuilder();
        sb.append("本期校验未通过 ").append(detail.get("currentFailCount")).append(" 条");
        Object prevFail = detail.get("previousFailCount");
        if (prevFail != null) {
            sb.append("，上期 ").append(prevFail).append(" 条");
        }
        sb.append('\n');

        Map<String, Object> instance = asMap(detail.get("instance"));
        if (instance.isEmpty()) {
            sb.append("流程：尚未发起\n");
        } else {
            sb.append("流程状态 ").append(str(instance.get("STATUS")))
                    .append("，当前节点 ").append(str(instance.get("CURRENT_NODE_CODE")))
                    .append("，发起人 ").append(str(instance.get("INITIATOR_NAME"))).append('\n');
        }

        List<Map<String, Object>> tasks = asList(detail.get("tasks"));
        if (!tasks.isEmpty()) {
            sb.append("任务：");
            for (Map<String, Object> t : tasks) {
                sb.append(str(t.get("NODE_NAME"))).append("/").append(str(t.get("ASSIGNEE_NAME")))
                        .append("/").append(str(t.get("STATUS"))).append("；");
            }
            sb.append('\n');
        }

        List<Map<String, Object>> opinions = asList(detail.get("opinions"));
        if (!opinions.isEmpty()) {
            sb.append("历史审批意见：");
            for (Map<String, Object> o : opinions) {
                sb.append(str(o.get("NODE_NAME"))).append(" ").append(str(o.get("APPROVER_NAME")))
                        .append(" ").append(str(o.get("RESULT")));
                if (StringUtils.hasText(str(o.get("OPINION")))) {
                    sb.append("「").append(str(o.get("OPINION"))).append("」");
                }
                sb.append("；");
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> asList(Object o) {
        return o instanceof List ? (List<Map<String, Object>>) o : Collections.emptyList();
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
