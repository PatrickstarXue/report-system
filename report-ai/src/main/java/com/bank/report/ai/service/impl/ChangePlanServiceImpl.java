package com.bank.report.ai.service.impl;

import com.bank.report.common.constant.AiQueryConstants;
import com.bank.report.ai.dto.SceneResultVO;
import com.bank.report.ai.service.ChangePlanService;
import com.bank.report.ai.util.IdGenerator;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.util.*;

/**
 * 新规变更拆解。
 *
 * 把「发文节选」和「模块现有字段 + 校验规则」一起交给模型，
 * 要求逐条输出变更项；解析出的清单落 SYS_AI_CHANGE_PLAN 待人工确认。
 * 解析失败时只保留模型原文，不写清单（宁可少落库，不落错数据）。
 */
@Slf4j
@Service
public class ChangePlanServiceImpl implements ChangePlanService {

    private static final String SCENE = "change";
    private static final int FIELD_LIMIT = 200;
    private static final int RULE_LIMIT = 80;

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SceneSupport support;

    @Override
    public List<Map<String, Object>> modules() {
        return jdbcTemplate.queryForList(
                "SELECT ID, MODULE_CODE, MODULE_NAME, REGULATOR FROM " + AiQueryConstants.T_META_MODULE
                        + " WHERE STATUS = 1 AND DELETED = 0 ORDER BY MODULE_CODE");
    }

    @Override
    public List<Map<String, Object>> plans(String moduleId, String status) {
        StringBuilder sql = new StringBuilder(
                "SELECT ID, MODULE_ID, CHANGE_TYPE, TARGET_NAME, CURRENT_VALUE, SUGGEST_VALUE,"
                        + " REASON, STATUS, CONFIRM_BY, CONFIRM_TIME, CREATE_TIME"
                        + " FROM SYS_AI_CHANGE_PLAN WHERE DELETED = 0");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(moduleId)) { sql.append(" AND MODULE_ID = ?"); args.add(moduleId); }
        if (StringUtils.hasText(status)) { sql.append(" AND STATUS = ?"); args.add(status); }
        sql.append(" ORDER BY CREATE_TIME DESC");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public SceneResultVO analyze(String moduleId, String document) {
        if (!StringUtils.hasText(moduleId)) throw new BusinessException(ResultCode.PARAM_ERROR, "请选择模块");
        if (!StringUtils.hasText(document)) throw new BusinessException(ResultCode.PARAM_ERROR, "请填写发文节选");

        String current = renderCurrent(moduleId);
        String summary = moduleName(moduleId) + "：现有字段 " + fieldCount(moduleId)
                + " 个、校验规则 " + ruleCount(moduleId) + " 条";

        String docText = truncate(document, 8000);
        Map<String, Object> vars = new HashMap<>();
        vars.put("document", docText);
        vars.put("current", current);

        // bizId 纳入文档指纹：同一天同一模块的不同发文节选不再互相覆盖缓存
        String bizId = moduleId + "|" + today() + "|" + fingerprint(docText);
        SceneResultVO vo = support.run(SCENE, bizId, vars, summary, null);
        if (vo.isExists() && StringUtils.hasText(vo.getContent())) {
            List<Map<String, Object>> plans = parsePlans(vo.getContent());
            if (!plans.isEmpty()) {
                savePlans(moduleId, plans);
                vo.setDetail(plans);
                vo.setSummary(summary + "；解析出 " + plans.size() + " 条待确认变更项");
            } else {
                vo.setSummary(summary + "；未解析出结构化变更项，仅保留模型原文");
            }
        }
        return vo;
    }

    private String today() {
        return java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
    }

    /** 文档内容指纹（SHA-256 前 16 位），用于区分同一模块不同发文节选的缓存 */
    private static String fingerprint(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", digest[i]));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(text == null ? 0 : text.hashCode());
        }
    }

    @Override
    public void confirm(String planId, String status) {
        if (!StringUtils.hasText(planId)) return;
        String s = "CONFIRMED".equalsIgnoreCase(status) ? "CONFIRMED" : "REJECTED";
        jdbcTemplate.update("UPDATE SYS_AI_CHANGE_PLAN SET STATUS = ?, CONFIRM_BY = ?, CONFIRM_TIME = ?"
                        + " WHERE ID = ? AND DELETED = 0",
                s, currentUserName(), new Timestamp(System.currentTimeMillis()), planId);
    }

    // ==================== 内部 ====================

    private String moduleName(String moduleId) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT MODULE_NAME FROM " + AiQueryConstants.T_META_MODULE + " WHERE ID = ?", moduleId);
        if (list.isEmpty()) return moduleId;
        Object name = list.get(0).get("MODULE_NAME");
        return name == null ? moduleId : String.valueOf(name);
    }

    private int fieldCount(String moduleId) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT COUNT(*) AS CNT FROM " + AiQueryConstants.T_META_FIELD + " f"
                        + " JOIN " + AiQueryConstants.T_META_MODEL + " m ON m.ID = f.MODEL_ID AND m.DELETED = 0"
                        + " WHERE f.DELETED = 0 AND m.MODULE_ID = ?", moduleId);
        return list.isEmpty() ? 0 : toInt(list.get(0).get("CNT"));
    }

    private int ruleCount(String moduleId) {
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT COUNT(*) AS CNT FROM " + AiQueryConstants.T_META_RULE + " WHERE DELETED = 0 AND STATUS = 1 AND MODULE_ID = ?",
                moduleId);
        return list.isEmpty() ? 0 : toInt(list.get(0).get("CNT"));
    }

    /** 模块现有字段与规则，作为对比基线 */
    private String renderCurrent(String moduleId) {
        StringBuilder sb = new StringBuilder();

        List<Map<String, Object>> fields = jdbcTemplate.queryForList(
                "SELECT m.MODEL_NAME, f.FIELD_CODE, f.FIELD_NAME, f.DATA_TYPE, f.DATA_LENGTH,"
                        + " f.NULLABLE, f.PRIMARY_KEY_FLG"
                        + " FROM " + AiQueryConstants.T_META_FIELD + " f"
                        + " JOIN " + AiQueryConstants.T_META_MODEL + " m ON m.ID = f.MODEL_ID AND m.DELETED = 0"
                        + " WHERE f.DELETED = 0 AND m.MODULE_ID = ?"
                        + " ORDER BY m.SORT_NO, f.SORT_NO", moduleId);
        sb.append("现有字段（共 ").append(fields.size()).append(" 个");
        if (fields.size() > FIELD_LIMIT) {
            fields = fields.subList(0, FIELD_LIMIT);
            sb.append("，仅列前 ").append(FIELD_LIMIT);
        }
        sb.append("）：\n");
        for (Map<String, Object> f : fields) {
            sb.append("- ").append(str(f.get("MODEL_NAME"))).append('.')
                    .append(str(f.get("FIELD_CODE"))).append(' ')
                    .append(str(f.get("FIELD_NAME"))).append(' ')
                    .append(str(f.get("DATA_TYPE")));
            if (f.get("DATA_LENGTH") != null) sb.append('(').append(str(f.get("DATA_LENGTH"))).append(')');
            if (toInt(f.get("PRIMARY_KEY_FLG")) == 1) sb.append(" 主键");
            if (toInt(f.get("NULLABLE")) == 0) sb.append(" 必填");
            sb.append('\n');
        }

        List<Map<String, Object>> rules = jdbcTemplate.queryForList(
                "SELECT RULE_CODE, RULE_NAME, RULE_LEVEL, TARGET_FIELD, EXPRESSION, ERROR_MESSAGE"
                        + " FROM " + AiQueryConstants.T_META_RULE + " WHERE DELETED = 0 AND STATUS = 1 AND MODULE_ID = ?"
                        + " ORDER BY PRIORITY", moduleId);
        sb.append("\n现有校验规则（共 ").append(rules.size()).append(" 条");
        if (rules.size() > RULE_LIMIT) {
            rules = rules.subList(0, RULE_LIMIT);
            sb.append("，仅列前 ").append(RULE_LIMIT);
        }
        sb.append("）：\n");
        for (Map<String, Object> r : rules) {
            sb.append("- ").append(str(r.get("RULE_CODE"))).append(' ')
                    .append(str(r.get("RULE_NAME"))).append(" [").append(str(r.get("RULE_LEVEL"))).append("]")
                    .append(" 字段=").append(str(r.get("TARGET_FIELD")))
                    .append(" 表达式=").append(str(r.get("EXPRESSION")))
                    .append(" 提示=").append(str(r.get("ERROR_MESSAGE")))
                    .append('\n');
        }
        return sb.toString();
    }

    /**
     * 解析模型输出的变更清单。
     *
     * 约定格式：每条一行，以「变更类型：」开头，字段用「|」分隔。
     * 解析不出来就返回空列表，调用方只保留原文。
     */
    private List<Map<String, Object>> parsePlans(String content) {
        List<Map<String, Object>> plans = new ArrayList<>();
        for (String raw : content.replace("\r\n", "\n").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            // 去掉列表符号与加粗
            line = line.replaceAll("^[-*+\\d.)\\s]+", "").replace("**", "").trim();
            if (!line.contains("|")) continue;

            String[] parts = line.split("\\|");
            if (parts.length < 2) continue;
            Map<String, Object> plan = new LinkedHashMap<>();
            plan.put("CHANGE_TYPE", parts[0].trim());
            plan.put("TARGET_NAME", parts.length > 1 ? parts[1].trim() : "");
            plan.put("CURRENT_VALUE", parts.length > 2 ? parts[2].trim() : "");
            plan.put("SUGGEST_VALUE", parts.length > 3 ? parts[3].trim() : "");
            plan.put("REASON", parts.length > 4 ? parts[4].trim() : "");
            if (plan.get("CHANGE_TYPE").toString().isEmpty()) continue;
            plans.add(plan);
        }
        return plans;
    }

    private void savePlans(String moduleId, List<Map<String, Object>> plans) {
        Timestamp now = new Timestamp(System.currentTimeMillis());
        for (Map<String, Object> p : plans) {
            jdbcTemplate.update("INSERT INTO SYS_AI_CHANGE_PLAN (ID, MODULE_ID, CHANGE_TYPE, TARGET_NAME,"
                            + " CURRENT_VALUE, SUGGEST_VALUE, REASON, STATUS, CREATE_TIME, DELETED)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, 0)",
                    IdGenerator.next(), moduleId,
                    truncate(str(p.get("CHANGE_TYPE")), 32),
                    truncate(str(p.get("TARGET_NAME")), 300),
                    truncate(str(p.get("CURRENT_VALUE")), 2000),
                    truncate(str(p.get("SUGGEST_VALUE")), 2000),
                    truncate(str(p.get("REASON")), 2000),
                    now);
        }
    }

    private String currentUserName() {
        com.bank.report.common.security.LoginUser user = com.bank.report.common.security.UserContext.get();
        if (user == null) return null;
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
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
