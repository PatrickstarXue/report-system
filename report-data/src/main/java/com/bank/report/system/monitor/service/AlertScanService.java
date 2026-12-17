package com.bank.report.system.monitor.service;

import com.bank.report.system.message.service.MessageService;
import com.bank.report.system.monitor.entity.Alert;
import com.bank.report.system.monitor.entity.AlertRule;
import com.bank.report.system.monitor.mapper.AlertMapper;
import com.bank.report.system.monitor.mapper.AlertRuleMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 预警扫描引擎：逐个启用指标判定，超阈值写 SYS_ALERT。
 *
 * <p>幂等策略：同一 INDICATOR + BIZ_ID 存在未关闭预警（OPEN/ACK/HANDLING）时跳过，
 * 不重复刷屏；已关闭/已忽略的允许再次触发（问题复发应重新预警）。</p>
 *
 * <p>数据源全部在业务库 RSFITOPR，与单体同库，可直接 JdbcTemplate 聚合查询。</p>
 */
@Service
public class AlertScanService {

    private static final Logger log = LoggerFactory.getLogger(AlertScanService.class);

    /** 视为“未关闭”的状态：这些状态存在时不再重复生成预警 */
    private static final List<String> UNCLOSED = new ArrayList<>();

    static {
        UNCLOSED.add("OPEN");
        UNCLOSED.add("ACK");
        UNCLOSED.add("HANDLING");
    }

    @Autowired private AlertMapper alertMapper;
    @Autowired private AlertRuleMapper alertRuleMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MessageService messageService;

    /**
     * 执行一次全量扫描。
     *
     * @return 本次扫描结果摘要（各指标命中与新增条数）
     */
    public Map<String, Object> scan(String operator) {
        String scanBatch = UUID.randomUUID().toString().replace("-", "");
        List<AlertRule> rules = alertRuleMapper.selectList(
                new QueryWrapper<AlertRule>().eq("DELETED", 0).orderByAsc("SORT_NO"));

        List<Map<String, Object>> details = new ArrayList<>();
        int totalCreated = 0;

        for (AlertRule rule : rules) {
            AlertIndicator indicator = AlertIndicator.of(rule.getIndicator());
            if (indicator == null) continue;

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("indicator", rule.getIndicator());
            item.put("indicatorName", rule.getIndicatorName());

            if (rule.getEnabled() == null || rule.getEnabled() != 1) {
                item.put("skipped", true);
                item.put("reason", "指标已停用");
                item.put("created", 0);
                details.add(item);
                continue;
            }

            try {
                List<Alert> candidates = detect(indicator, rule);
                int created = 0;
                for (Alert alert : candidates) {
                    Alert existing = findOpen(alert.getIndicator(), alert.getBizId());
                    if (existing != null) {
                        // 已存在未关闭预警：不重复生成，但为未同步过的预警补发站内消息（幂等去重）
                        syncMessage(existing);
                        continue;
                    }
                    alert.setId(null);
                    alert.setAlertNo(nextAlertNo());
                    alert.setScanBatch(scanBatch);
                    alert.setStatus("OPEN");
                    alert.setCreateBy(operator);
                    alert.setCreateTime(LocalDateTime.now());
                    alert.setUpdateBy(operator);
                    alert.setUpdateTime(LocalDateTime.now());
                    alert.setDeleted(0);
                    alertMapper.insert(alert);
                    created++;
                    syncMessage(alert);
                }
                item.put("hit", candidates.size());
                item.put("created", created);
                totalCreated += created;
            } catch (Exception e) {
                log.warn("预警指标 {} 扫描失败: {}", rule.getIndicator(), e.getMessage());
                item.put("error", e.getMessage());
                item.put("created", 0);
            }
            details.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scanBatch", scanBatch);
        result.put("scanTime", LocalDateTime.now());
        result.put("totalCreated", totalCreated);
        result.put("details", details);
        return result;
    }

    private Alert findOpen(String indicator, String bizId) {
        QueryWrapper<Alert> w = new QueryWrapper<Alert>()
                .eq("DELETED", 0)
                .eq("INDICATOR", indicator)
                .in("STATUS", UNCLOSED);
        if (bizId == null || bizId.isEmpty()) {
            w.isNull("BIZ_ID");
        } else {
            w.eq("BIZ_ID", bizId);
        }
        w.orderByDesc("CREATE_TIME");
        List<Alert> list = alertMapper.selectList(w);
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    /**
     * 预警同步到站内消息（SITE，类别 ALERT）。
     *
     * <p>幂等：同一预警（BIZ_ID=预警ID）已有消息记录时跳过，避免人工/定时重复扫描刷屏；
     * 已存在但未同步过的历史未关闭预警会在下次扫描时补发一次。
     * 接收人 = 拥有「预警监控」菜单权限（menu:monitor:alert）的启用用户，兜底为超级管理员。
     * 消息推送失败只记日志，不影响预警生成。</p>
     */
    private void syncMessage(Alert alert) {
        if (alert == null || alert.getId() == null || alert.getId().isEmpty()) return;
        try {
            Long exists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM SYS_MESSAGE WHERE CATEGORY = 'ALERT' AND BIZ_ID = ? AND DELETED = 0",
                    Long.class, alert.getId());
            if (exists != null && exists > 0) return;

            List<Map<String, Object>> receivers = alertReceivers();
            if (receivers == null || receivers.isEmpty()) return;

            String title = truncate("预警通知（" + levelLabel(alert.getAlertLevel()) + "）："
                    + nvl(alert.getAlertTitle(), "监控预警"), 200);
            String content = truncate(nvl(alert.getAlertContent(), alert.getAlertTitle()), 1000);
            String linkUrl = "/monitor/alert?alertId=" + alert.getId();
            for (Map<String, Object> receiver : receivers) {
                String userId = str(receiver.get("ID"));
                if (userId == null || userId.isEmpty()) continue;
                messageService.push(userId, str(receiver.get("REAL_NAME")), "ALERT", title, content,
                        alert.getId(), linkUrl, alert.getModuleId(), alert.getModuleName());
            }
        } catch (Exception e) {
            log.warn("预警站内消息同步失败 alertId={} error={}", alert.getId(), e.getMessage());
        }
    }

    /** 接收人：有预警监控菜单权限的启用用户；无人配置时退回启用中的超级管理员 */
    private List<Map<String, Object>> alertReceivers() {
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
                "SELECT DISTINCT u.ID, u.REAL_NAME FROM SYS_USER u "
                        + "JOIN SYS_USER_ROLE ur ON ur.USER_ID = u.ID "
                        + "JOIN SYS_ROLE r ON r.ID = ur.ROLE_ID AND r.DELETED = 0 AND r.STATUS = 1 "
                        + "JOIN SYS_ROLE_PERMISSION rp ON rp.ROLE_ID = r.ID "
                        + "JOIN SYS_PERMISSION p ON p.ID = rp.PERMISSION_ID AND p.DELETED = 0 AND p.STATUS = 1 "
                        + "WHERE u.DELETED = 0 AND u.STATUS = 1 AND p.PERM_CODE = 'menu:monitor:alert'");
        if (users != null && !users.isEmpty()) return users;
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT u.ID, u.REAL_NAME FROM SYS_USER u "
                        + "JOIN SYS_USER_ROLE ur ON ur.USER_ID = u.ID "
                        + "JOIN SYS_ROLE r ON r.ID = ur.ROLE_ID AND r.DELETED = 0 AND r.STATUS = 1 "
                        + "WHERE u.DELETED = 0 AND u.STATUS = 1 AND r.ROLE_CODE = 'SUPER_ADMIN'");
    }

    private static String levelLabel(String level) {
        if ("HIGH".equalsIgnoreCase(level)) return "高";
        if ("MEDIUM".equalsIgnoreCase(level)) return "中";
        if ("LOW".equalsIgnoreCase(level)) return "低";
        return nvl(level, "提示");
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ================= 各指标判定 =================

    private List<Alert> detect(AlertIndicator indicator, AlertRule rule) {
        switch (indicator) {
            case OVERDUE:           return detectOverdue(rule);
            case REPORT_FAILED:     return detectReportFailed(rule);
            case VALIDATION_FAILED: return detectValidationFailed(rule);
            case JOB_FAILED:        return detectJobFailed(rule);
            case TODO_OVERDUE:      return detectTodoOverdue(rule);
            default:                return new ArrayList<>();
        }
    }

    /**
     * 应报未报：模块当期已过报送截止日，但该模块下仍有报表未生成（无 COMPLETED 记录）。
     *
     * <p>判定口径：当期期次 = 当前日期所在周期末（月报→月末、季报→季末、年报→年末、日报→当日）。
     * 截止日从 SYS_META_MODULE.DEADLINE 取第一个数字作为“当月第 N 天”，未配置按 15 号兜底。</p>
     */
    private List<Alert> detectOverdue(AlertRule rule) {
        int threshold = intOrDefault(rule.getThreshold(), 0);
        LocalDate today = LocalDate.now();

        String sql = "SELECT m.ID, m.MODULE_NAME, m.MODULE_CODE, m.REPORT_CYCLE, m.DEADLINE, "
                + "  (SELECT COUNT(*) FROM SYS_META_MODEL mo WHERE mo.MODULE_ID = m.ID AND mo.DELETED = 0 AND mo.STATUS = 1) AS MODEL_CNT, "
                + "  (SELECT COUNT(*) FROM SYS_REPORT_GENERATION g "
                + "     WHERE g.MODULE_ID = m.ID AND g.DELETED = 0 AND g.STATUS = 'COMPLETED' AND g.PERIOD = ?) AS DONE_CNT "
                + "FROM SYS_META_MODULE m "
                + "WHERE m.DELETED = 0 AND m.STATUS = 1";

        List<Alert> list = new ArrayList<>();
        for (String cycle : new String[]{"DAILY", "MONTHLY", "QUARTERLY", "YEARLY"}) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql,
                    periodOf(today, cycle));
            for (Map<String, Object> row : rows) {
                if (!cycle.equalsIgnoreCase(str(row.get("REPORT_CYCLE")))) continue;
                int modelCnt = num(row.get("MODEL_CNT"));
                if (modelCnt <= 0) continue;
                int doneCnt = num(row.get("DONE_CNT"));
                if (doneCnt >= modelCnt) continue;

                LocalDate due = deadlineOf(today, str(row.get("DEADLINE")));
                if (!today.isAfter(due)) continue;

                int pending = modelCnt - doneCnt;
                if (pending <= threshold) continue;

                String moduleId = str(row.get("ID"));
                String period = periodOf(today, cycle);
                Alert a = new Alert();
                a.setIndicator(AlertIndicator.OVERDUE.name());
                a.setAlertLevel(nvl(rule.getAlertLevel(), "HIGH"));
                a.setModuleId(moduleId);
                a.setModuleName(str(row.get("MODULE_NAME")));
                a.setPeriod(period);
                a.setBizId(moduleId + "|" + period);
                a.setBizType("MODULE_PERIOD");
                a.setMetricValue(String.valueOf(pending));
                a.setThreshold(String.valueOf(threshold));
                a.setAlertTitle("应报未报：" + str(row.get("MODULE_NAME")) + " 期次 " + period);
                a.setAlertContent("该模块共 " + modelCnt + " 张报表，已完成 " + doneCnt
                        + " 张，尚有 " + pending + " 张未生成；报送截止日 " + due + "，已逾期。");
                list.add(a);
            }
        }
        return list;
    }

    /** 报表生成失败：最新期次内状态为 FAILED 的报表 */
    private List<Alert> detectReportFailed(AlertRule rule) {
        int threshold = intOrDefault(rule.getThreshold(), 0);
        String sql = "SELECT g.ID, g.MODEL_ID, g.PERIOD, g.MESSAGE, g.START_TIME, g.OPERATOR_NAME, "
                + "       mo.MODEL_NAME, mo.MODULE_ID, m.MODULE_NAME "
                + "FROM SYS_REPORT_GENERATION g "
                + "LEFT JOIN SYS_META_MODEL mo ON mo.ID = g.MODEL_ID "
                + "LEFT JOIN SYS_META_MODULE m ON m.ID = g.MODULE_ID "
                + "WHERE g.DELETED = 0 AND g.STATUS = 'FAILED' "
                + "ORDER BY g.START_TIME DESC";

        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql)) {
            grouped.computeIfAbsent(str(row.get("MODEL_ID")) + "|" + str(row.get("PERIOD")),
                    k -> new ArrayList<>()).add(row);
        }

        List<Alert> list = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> e : grouped.entrySet()) {
            List<Map<String, Object>> rows = e.getValue();
            if (rows.size() <= threshold) continue;
            Map<String, Object> first = rows.get(0);
            Alert a = new Alert();
            a.setIndicator(AlertIndicator.REPORT_FAILED.name());
            a.setAlertLevel(nvl(rule.getAlertLevel(), "HIGH"));
            a.setModuleId(str(first.get("MODULE_ID")));
            a.setModuleName(str(first.get("MODULE_NAME")));
            a.setPeriod(str(first.get("PERIOD")));
            a.setBizId(e.getKey());
            a.setBizType("MODEL_PERIOD");
            a.setMetricValue(String.valueOf(rows.size()));
            a.setThreshold(String.valueOf(threshold));
            a.setAlertTitle("报表生成失败：" + nvl(str(first.get("MODEL_NAME")), str(first.get("MODEL_ID")))
                    + " 期次 " + str(first.get("PERIOD")));
            a.setAlertContent("失败次数 " + rows.size() + "，" + nvl(str(first.get("MESSAGE")), "无错误信息"));
            list.add(a);
        }
        return list;
    }

    /**
     * 校验不通过：按「报表 + 期次」统计未处理的不通过规则数。
     *
     * <p>注意 SYS_VALIDATION_RESULT.STATUS 语义：OPEN=未处理的不通过明细，
     * FIXED=已修正、IGNORED=已忽略，只有 OPEN 计入不通过。</p>
     */
    private List<Alert> detectValidationFailed(AlertRule rule) {
        int threshold = intOrDefault(rule.getThreshold(), 0);
        String sql = "SELECT r.MODEL_ID, r.PERIOD, r.MODULE_ID, COUNT(*) CNT, "
                + "       mo.MODEL_NAME, m.MODULE_NAME "
                + "FROM SYS_VALIDATION_RESULT r "
                + "LEFT JOIN SYS_META_MODEL mo ON mo.ID = r.MODEL_ID "
                + "LEFT JOIN SYS_META_MODULE m ON m.ID = r.MODULE_ID "
                + "WHERE r.DELETED = 0 AND r.STATUS = 'OPEN' "
                + "  AND r.PERIOD IS NOT NULL AND r.PERIOD <> '' "
                + "GROUP BY r.MODEL_ID, r.PERIOD, r.MODULE_ID, mo.MODEL_NAME, m.MODULE_NAME "
                + "HAVING COUNT(*) > ?";

        List<Alert> list = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, threshold)) {
            int cnt = num(row.get("CNT"));
            Alert a = new Alert();
            a.setIndicator(AlertIndicator.VALIDATION_FAILED.name());
            a.setAlertLevel(nvl(rule.getAlertLevel(), "MEDIUM"));
            a.setModuleId(str(row.get("MODULE_ID")));
            a.setModuleName(str(row.get("MODULE_NAME")));
            a.setPeriod(str(row.get("PERIOD")));
            a.setBizId(str(row.get("MODEL_ID")) + "|" + str(row.get("PERIOD")));
            a.setBizType("MODEL_PERIOD");
            a.setMetricValue(String.valueOf(cnt));
            a.setThreshold(String.valueOf(threshold));
            a.setAlertTitle("校验不通过：" + nvl(str(row.get("MODEL_NAME")), str(row.get("MODEL_ID")))
                    + " 期次 " + str(row.get("PERIOD")));
            a.setAlertContent("存在 " + cnt + " 条未处理的不通过明细。");
            list.add(a);
        }
        return list;
    }

    /** 调度作业失败：近 24 小时内失败的执行记录，按作业聚合 */
    private List<Alert> detectJobFailed(AlertRule rule) {
        int threshold = intOrDefault(rule.getThreshold(), 0);
        String sql = "SELECT JOB_ID, JOB_NAME, COUNT(*) CNT, MAX(START_TIME) LAST_TIME, MAX(MESSAGE) MSG "
                + "FROM SYS_JOB_EXECUTION "
                + "WHERE DELETED = 0 AND STATUS = 'FAILED' "
                + "  AND START_TIME >= ? "
                + "GROUP BY JOB_ID, JOB_NAME "
                + "HAVING COUNT(*) > ? "
                + "ORDER BY CNT DESC";

        LocalDateTime since = LocalDateTime.now().minusHours(24);
        List<Alert> list = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, since, threshold)) {
            int cnt = num(row.get("CNT"));
            String jobId = str(row.get("JOB_ID"));
            Alert a = new Alert();
            a.setIndicator(AlertIndicator.JOB_FAILED.name());
            a.setAlertLevel(nvl(rule.getAlertLevel(), "HIGH"));
            a.setBizId(jobId);
            a.setBizType("JOB");
            a.setMetricValue(String.valueOf(cnt));
            a.setThreshold(String.valueOf(threshold));
            a.setAlertTitle("调度作业失败：" + nvl(str(row.get("JOB_NAME")), jobId));
            a.setAlertContent("近 24 小时失败 " + cnt + " 次，最近失败时间 "
                    + str(row.get("LAST_TIME")) + "；" + nvl(str(row.get("MSG")), ""));
            list.add(a);
        }
        return list;
    }

    /** 待办超时：PENDING 待办已超过 DUE_TIME 指定小时数仍未处理 */
    private List<Alert> detectTodoOverdue(AlertRule rule) {
        int threshold = intOrDefault(rule.getThreshold(), 24);
        String sql = "SELECT t.ID, t.INSTANCE_ID, t.NODE_NAME, t.ASSIGNEE_ID, t.ASSIGNEE_NAME, t.DUE_TIME "
                + "FROM SYS_WF_TASK t "
                + "WHERE t.DELETED = 0 AND t.STATUS = 'PENDING' AND t.DUE_TIME IS NOT NULL "
                + "  AND t.DUE_TIME < ? "
                + "ORDER BY t.DUE_TIME";

        LocalDateTime deadline = LocalDateTime.now().minusHours(threshold);
        List<Alert> list = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, deadline)) {
            String taskId = str(row.get("ID"));
            Alert a = new Alert();
            a.setIndicator(AlertIndicator.TODO_OVERDUE.name());
            a.setAlertLevel(nvl(rule.getAlertLevel(), "MEDIUM"));
            a.setBizId(taskId);
            a.setBizType("WF_TASK");
            a.setMetricValue(String.valueOf(threshold));
            a.setThreshold(String.valueOf(threshold));
            a.setAlertTitle("待办超时：" + nvl(str(row.get("NODE_NAME")), "审批待办")
                    + "（" + nvl(str(row.get("ASSIGNEE_NAME")), "未指派") + "）");
            a.setAlertContent("应办理时间 " + str(row.get("DUE_TIME"))
                    + "，已超时 " + threshold + " 小时以上仍未处理。");
            list.add(a);
        }
        return list;
    }

    // ================= 工具方法 =================

    /** 按报送周期给出当期期次（8 位 YYYYMMDD） */
    private String periodOf(LocalDate date, String cycle) {
        String c = cycle == null ? "MONTHLY" : cycle.trim().toUpperCase();
        LocalDate end;
        if ("DAILY".equals(c)) {
            end = date;
        } else if ("QUARTERLY".equals(c)) {
            int q = (date.getMonthValue() - 1) / 3;
            end = YearMonth.of(date.getYear(), q * 3 + 3).atEndOfMonth();
        } else if ("YEARLY".equals(c)) {
            end = date.withDayOfYear(date.lengthOfYear());
        } else {
            end = date.withDayOfMonth(date.lengthOfMonth());
        }
        return end.format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    /**
     * 解析模块截止日：DEADLINE 形如 "10th working day" / "T+1" / "15"，
     * 取第一个数字作为当月第 N 天；无数字时按 15 号兜底。超过当月天数取月末。
     */
    private LocalDate deadlineOf(LocalDate base, String deadline) {
        int day = 15;
        if (deadline != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+").matcher(deadline);
            if (m.find()) {
                int n = Integer.parseInt(m.group());
                if (n >= 1 && n <= 31) day = n;
            }
        }
        YearMonth ym = YearMonth.of(base.getYear(), base.getMonthValue());
        return ym.atDay(Math.min(day, ym.lengthOfMonth()));
    }

    private String nextAlertNo() {
        return "AL" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", (int) (Math.random() * 10000));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String nvl(String v, String def) {
        return v == null || v.isEmpty() ? def : v;
    }

    private static int num(Object o) {
        if (o instanceof Number) return ((Number) o).intValue();
        try {
            return Integer.parseInt(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }

    private static int intOrDefault(String v, int def) {
        try {
            return v == null ? def : Integer.parseInt(v.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
