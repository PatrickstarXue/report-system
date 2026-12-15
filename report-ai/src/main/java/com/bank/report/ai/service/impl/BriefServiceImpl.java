package com.bank.report.ai.service.impl;

import com.bank.report.common.constant.AiQueryConstants;
import com.bank.report.common.util.OverviewClassifier;
import com.bank.report.ai.client.ChatResult;
import com.bank.report.ai.dto.BriefModuleVO;
import com.bank.report.ai.dto.BriefVO;
import com.bank.report.ai.service.AiService;
import com.bank.report.ai.service.BriefService;
import com.bank.report.ai.service.InsightService;
import com.bank.report.common.util.PeriodUtil;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 报送简报。
 *
 * 数据全部由 SQL 聚合，不经过其他服务（AI 服务不依赖 portal/meta 的接口，
 * 避免跨服务调用链；口径与 PortalOverviewServiceImpl 保持一致）。
 * 模型只负责把结构化进度写成给管理层看的文字，不参与任何数据计算。
 */
@Slf4j
@Service
public class BriefServiceImpl implements BriefService {

    /** 经办节点编码，与 report-wf / report-portal 同值（收敛于 AiQueryConstants） */
    private static final String OPERATOR_NODE_CODE = AiQueryConstants.OPERATOR_NODE_CODE;

    private static final String SCENE = "brief";
    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AiService aiService;
    @Autowired private InsightService insightService;

    // ==================== 对外接口 ====================

    @Override
    public BriefVO snapshot() {
        BriefVO vo = new BriefVO();
        List<ModuleRow> modules = loadModules();
        if (modules.isEmpty()) return vo;

        Map<String, List<ModelRow>> modelsByModule = loadModels();
        Map<String, String> genStatus = loadGenerationStatus();
        Map<String, String> genMessage = loadGenerationMessage();
        Map<String, WfState> wfStates = loadWorkflowState();
        Map<String, Integer> validationFailed = loadValidationFailed();
        Map<String, TaskStat> taskStats = loadPendingTasks();
        Map<String, Set<String>> roleUsers = loadRoleUsers();
        Map<String, Set<String>> generateUsersByModel = loadGenerateUsersByModel();
        Map<String, String> userNames = loadUserNames();

        LocalDate today = LocalDate.now();
        for (ModuleRow module : modules) {
            BriefModuleVO m = new BriefModuleVO();
            m.setModuleId(module.id);
            m.setModuleCode(module.code);
            m.setModuleName(module.name);
            m.setRegulatorLabel(PeriodUtil.regulatorLabel(module.regulator));
            m.setCycleLabel(PeriodUtil.cycleLabel(module.cycle));
            m.setDeadline(module.deadline);
            m.setPeriod(PeriodUtil.currentPeriod(today, module.cycle));

            List<ModelRow> models = modelsByModule.getOrDefault(module.id, Collections.emptyList());
            m.setModelCount(models.size());

            Set<String> generateUsers = new LinkedHashSet<>();
            for (ModelRow model : models) {
                String key = model.id + "|" + m.getPeriod();
                classify(m, wfStates.get(key), genStatus.get(key));
                m.setValidationFailedCount(m.getValidationFailedCount()
                        + validationFailed.getOrDefault(key, 0));
                TaskStat ts = taskStats.get(key);
                if (ts != null) {
                    m.setPendingTaskCount(m.getPendingTaskCount() + ts.pending);
                    m.setOverdueTaskCount(m.getOverdueTaskCount() + ts.overdue);
                }
                String msg = genMessage.get(key);
                if (StringUtils.hasText(msg) && !StringUtils.hasText(m.getFailureMessage())) {
                    m.setFailureMessage(msg);
                }
                generateUsers.addAll(generateUsersByModel.getOrDefault(model.id, Collections.emptySet()));
            }

            m.setNotStartedCount(Math.max(0, m.getModelCount() - m.getCompletedCount()
                    - m.getOperatingCount() - m.getReviewingCount() - m.getFailedCount()
                    - m.getGeneratedCount()));
            m.setOwners(resolveOwners(module.respRole, roleUsers, generateUsers, userNames));
            finalizeStatus(m);
            vo.getModules().add(m);
        }
        summarize(vo);
        return vo;
    }

    @Override
    public BriefVO latest() {
        BriefVO vo = snapshot();
        fillFromCache(vo);
        return vo;
    }

    @Override
    public BriefVO generate() {
        BriefVO vo = snapshot();
        String bizId = LocalDate.now().format(BASIC);
        vo.setBizId(bizId);

        if (vo.getModules().isEmpty()) {
            vo.setErrorMessage("当前没有已启用的报送模块，无法生成简报");
            return vo;
        }

        Map<String, Object> vars = new HashMap<>();
        vars.put("period", bizId);
        vars.put("modules", renderModules(vo.getModules()));

        LoginUser user = UserContext.get();
        String userName = user == null ? null
                : (StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());

        ChatResult result = aiService.ask(SCENE, bizId, vars);
        if (!result.isSuccess()) {
            vo.setErrorMessage(result.getErrorMessage());
            // 模型失败时仍把上一次缓存带回来，页面不至于空白
            fillFromCache(vo);
            return vo;
        }

        insightService.save(InsightService.InsightRecord.of(SCENE, bizId, result, userName));
        applyResult(vo, result, bizId, userName, false);
        return vo;
    }

    @Override
    public String renderModules(List<BriefModuleVO> modules) {
        StringBuilder sb = new StringBuilder();
        for (BriefModuleVO m : modules) {
            sb.append("- ").append(m.getModuleName())
                    .append("（").append(m.getRegulatorLabel()).append("，").append(m.getCycleLabel());
            if (StringUtils.hasText(m.getDeadline())) sb.append("，截止 ").append(m.getDeadline());
            sb.append("，期次 ").append(m.getPeriod()).append("）：")
                    .append("状态=").append(m.getStatusLabel())
                    .append("，报表 ").append(m.getModelCount()).append(" 张")
                    .append("（已完成 ").append(m.getCompletedCount())
                    .append("，经办中 ").append(m.getOperatingCount())
                    .append("，审批中 ").append(m.getReviewingCount())
                    .append("，已生成待提交 ").append(m.getGeneratedCount())
                    .append("，失败 ").append(m.getFailedCount())
                    .append("，未开始 ").append(m.getNotStartedCount()).append("）")
                    .append("，校验未通过 ").append(m.getValidationFailedCount()).append(" 条")
                    .append("，待办 ").append(m.getPendingTaskCount()).append(" 项");
            if (m.getOverdueTaskCount() > 0) {
                sb.append("（其中超期 ").append(m.getOverdueTaskCount()).append(" 项）");
            }
            if (StringUtils.hasText(m.getOwners())) {
                sb.append("，负责人 ").append(m.getOwners());
            }
            if (StringUtils.hasText(m.getFailureMessage())) {
                sb.append("，失败原因：").append(truncate(m.getFailureMessage(), 120));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    // ==================== 组装 ====================

    private void fillFromCache(BriefVO vo) {
        String bizId = LocalDate.now().format(BASIC);
        vo.setBizId(bizId);
        InsightService.InsightRecord record = insightService.find(SCENE, bizId);
        if (record == null) {
            vo.setExists(false);
            return;
        }
        vo.setExists(true);
        vo.setCached(true);
        vo.setContent(record.content);
        vo.setModel(record.model);
        vo.setLatencyMs(record.latencyMs);
        vo.setPromptTokens(record.promptTokens);
        vo.setCompletionTokens(record.completionTokens);
        vo.setGenerateTime(record.createTime);
        vo.setGenerateBy(record.createBy);
    }

    private void applyResult(BriefVO vo, ChatResult result, String bizId, String userName, boolean cached) {
        vo.setExists(true);
        vo.setCached(cached);
        vo.setContent(result.getContent());
        vo.setModel(result.getModel());
        vo.setLatencyMs(result.getLatencyMs());
        vo.setPromptTokens(result.getPromptTokens());
        vo.setCompletionTokens(result.getCompletionTokens());
        vo.setBizId(bizId);
        vo.setGenerateBy(userName);
        vo.setGenerateTime(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                .format(new java.util.Date()));
        vo.setErrorMessage(null);
    }

    /** 单张表的进度归类，口径收敛于 report-common 的 OverviewClassifier */
    private void classify(BriefModuleVO m, WfState wf, String gen) {
        OverviewClassifier.Bucket b = OverviewClassifier.classify(
                wf == null ? null : wf.status, wf == null ? null : wf.nodeCode,
                gen, OPERATOR_NODE_CODE);
        switch (b) {
            case COMPLETED: m.setCompletedCount(m.getCompletedCount() + 1); break;
            case OPERATING: m.setOperatingCount(m.getOperatingCount() + 1); break;
            case REVIEWING: m.setReviewingCount(m.getReviewingCount() + 1); break;
            case FAILED: m.setFailedCount(m.getFailedCount() + 1); break;
            case GENERATED: m.setGeneratedCount(m.getGeneratedCount() + 1); break;
            default: break;
        }
    }

    private void finalizeStatus(BriefModuleVO m) {
        int total = m.getModelCount();
        String status;
        if (total == 0) status = "NOT_STARTED";
        else if (m.getOperatingCount() > 0) status = "OPERATING";
        else if (m.getReviewingCount() > 0) status = "REVIEWING";
        else if (m.getFailedCount() > 0) status = "FAILED";
        else if (m.getCompletedCount() == total) status = "COMPLETED";
        else if (m.getGeneratedCount() > 0 || m.getCompletedCount() > 0) status = "PARTIAL";
        else status = "NOT_STARTED";
        m.setStatus(status);
        m.setStatusLabel(statusLabel(status));
    }

    private void summarize(BriefVO vo) {
        BriefVO.Stats s = vo.getStats();
        s.setModuleCount(vo.getModules().size());
        for (BriefModuleVO m : vo.getModules()) {
            s.setModelCount(s.getModelCount() + m.getModelCount());
            s.setValidationFailedCount(s.getValidationFailedCount() + m.getValidationFailedCount());
            s.setPendingTaskCount(s.getPendingTaskCount() + m.getPendingTaskCount());
            s.setOverdueTaskCount(s.getOverdueTaskCount() + m.getOverdueTaskCount());
            s.setFailedModelCount(s.getFailedModelCount() + m.getFailedCount());
            if ("COMPLETED".equals(m.getStatus())) s.setCompletedModules(s.getCompletedModules() + 1);
            else if ("NOT_STARTED".equals(m.getStatus())) s.setNotStartedModules(s.getNotStartedModules() + 1);
            else s.setActiveModules(s.getActiveModules() + 1);
        }
    }

    private String resolveOwners(String respRole, Map<String, Set<String>> roleUsers,
                                 Set<String> generateUsers, Map<String, String> userNames) {
        Set<String> ids = new LinkedHashSet<>();
        if (StringUtils.hasText(respRole)) {
            for (String code : respRole.split("[,，;；\\s]+")) {
                if (!StringUtils.hasText(code)) continue;
                ids.addAll(roleUsers.getOrDefault(code, Collections.emptySet()));
            }
        }
        if (ids.isEmpty()) ids.addAll(generateUsers);

        List<String> names = new ArrayList<>();
        for (String id : ids) {
            String name = userNames.get(id);
            if (StringUtils.hasText(name)) names.add(name);
        }
        return names.isEmpty() ? null : String.join("、", names);
    }

    // ==================== SQL ====================

    private List<ModuleRow> loadModules() {
        return jdbcTemplate.query("SELECT ID, MODULE_CODE, MODULE_NAME, REGULATOR, REPORT_CYCLE, DEADLINE, RESP_ROLE"
                        + " FROM " + AiQueryConstants.T_META_MODULE + " WHERE STATUS = 1 AND DELETED = 0 ORDER BY MODULE_CODE",
                (rs, i) -> {
                    ModuleRow r = new ModuleRow();
                    r.id = rs.getString("ID");
                    r.code = rs.getString("MODULE_CODE");
                    r.name = rs.getString("MODULE_NAME");
                    r.regulator = rs.getString("REGULATOR");
                    r.cycle = rs.getString("REPORT_CYCLE");
                    r.deadline = rs.getString("DEADLINE");
                    r.respRole = rs.getString("RESP_ROLE");
                    return r;
                });
    }

    private Map<String, List<ModelRow>> loadModels() {
        Map<String, List<ModelRow>> map = new HashMap<>();
        jdbcTemplate.query("SELECT ID, MODULE_ID, MODEL_NAME FROM " + AiQueryConstants.T_META_MODEL
                        + " WHERE DELETED = 0 AND (STATUS IS NULL OR STATUS <> 0)",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    ModelRow r = new ModelRow();
                    r.id = rs.getString("ID");
                    r.moduleId = rs.getString("MODULE_ID");
                    r.name = rs.getString("MODEL_NAME");
                    if (StringUtils.hasText(r.moduleId)) {
                        map.computeIfAbsent(r.moduleId, k -> new ArrayList<>()).add(r);
                    }
                });
        return map;
    }

    /** modelId|period -> 最新生成状态 */
    private Map<String, String> loadGenerationStatus() {
        Map<String, String> map = new HashMap<>();
        jdbcTemplate.query("SELECT BIZ_ID, STATUS FROM ("
                        + " SELECT MODEL_ID || '|' || PERIOD AS BIZ_ID, STATUS,"
                        + " ROW_NUMBER() OVER (PARTITION BY MODEL_ID, PERIOD ORDER BY CREATE_TIME DESC) RN"
                        + " FROM " + AiQueryConstants.T_REPORT_GENERATION + " WHERE DELETED = 0) WHERE RN = 1",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = rs.getString("BIZ_ID");
                    if (StringUtils.hasText(key)) map.put(key, rs.getString("STATUS"));
                });
        return map;
    }

    /** modelId|period -> 最新一次失败原因 */
    private Map<String, String> loadGenerationMessage() {
        Map<String, String> map = new HashMap<>();
        jdbcTemplate.query("SELECT BIZ_ID, MESSAGE FROM ("
                        + " SELECT MODEL_ID || '|' || PERIOD AS BIZ_ID, MESSAGE,"
                        + " ROW_NUMBER() OVER (PARTITION BY MODEL_ID, PERIOD ORDER BY CREATE_TIME DESC) RN"
                        + " FROM " + AiQueryConstants.T_REPORT_GENERATION + " WHERE DELETED = 0 AND STATUS = 'FAILED') WHERE RN = 1",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = rs.getString("BIZ_ID");
                    String msg = AiQueryConstants.stripApprovalOpinion(rs.getString("MESSAGE"));
                    if (StringUtils.hasText(key) && StringUtils.hasText(msg)) map.put(key, msg);
                });
        return map;
    }

    /** modelId|period -> 最新流程实例状态与当前节点 */
    private Map<String, WfState> loadWorkflowState() {
        Map<String, WfState> map = new HashMap<>();
        jdbcTemplate.query("SELECT BIZ_ID, STATUS, CURRENT_NODE_CODE FROM ("
                        + " SELECT BIZ_ID, STATUS, CURRENT_NODE_CODE,"
                        + " ROW_NUMBER() OVER (PARTITION BY BIZ_ID ORDER BY START_TIME DESC) RN"
                        + " FROM " + AiQueryConstants.T_WF_INSTANCE + " WHERE DELETED = 0 AND BIZ_TYPE = 'REPORT_GENERATION') WHERE RN = 1",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = rs.getString("BIZ_ID");
                    if (!StringUtils.hasText(key)) return;
                    WfState s = new WfState();
                    s.status = rs.getString("STATUS");
                    s.nodeCode = rs.getString("CURRENT_NODE_CODE");
                    map.put(key, s);
                });
        return map;
    }

    /** modelId|period -> 校验未通过条数 */
    private Map<String, Integer> loadValidationFailed() {
        Map<String, Integer> map = new HashMap<>();
        jdbcTemplate.query("SELECT MODEL_ID || '|' || PERIOD AS BIZ_ID, COUNT(*) AS CNT"
                        + " FROM " + AiQueryConstants.T_VALIDATION_RESULT + " WHERE DELETED = 0 AND PERIOD IS NOT NULL"
                        + " GROUP BY MODEL_ID, PERIOD",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = rs.getString("BIZ_ID");
                    if (StringUtils.hasText(key)) map.put(key, rs.getInt("CNT"));
                });
        return map;
    }

    /** modelId|period -> 待办数与超期数（超期按 DUE_TIME < 当前时间判定） */
    private Map<String, TaskStat> loadPendingTasks() {
        Map<String, TaskStat> map = new HashMap<>();
        jdbcTemplate.query("SELECT i.BIZ_ID AS BIZ_ID,"
                        + " COUNT(*) AS PENDING,"
                        + " SUM(CASE WHEN t.DUE_TIME IS NOT NULL AND t.DUE_TIME < CURRENT_TIMESTAMP THEN 1 ELSE 0 END) AS OVERDUE"
                        + " FROM " + AiQueryConstants.T_WF_TASK + " t"
                        + " JOIN " + AiQueryConstants.T_WF_INSTANCE + " i ON i.ID = t.INSTANCE_ID AND i.DELETED = 0"
                        + " WHERE t.DELETED = 0 AND t.STATUS = 'PENDING' AND i.BIZ_TYPE = 'REPORT_GENERATION'"
                        + " GROUP BY i.BIZ_ID",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = rs.getString("BIZ_ID");
                    if (!StringUtils.hasText(key)) return;
                    TaskStat s = new TaskStat();
                    s.pending = rs.getInt("PENDING");
                    s.overdue = rs.getInt("OVERDUE");
                    map.put(key, s);
                });
        return map;
    }

    /** 角色编码 -> 用户ID */
    private Map<String, Set<String>> loadRoleUsers() {
        Map<String, Set<String>> map = new HashMap<>();
        jdbcTemplate.query("SELECT r.ROLE_CODE AS ROLE_CODE, ur.USER_ID AS USER_ID"
                        + " FROM " + AiQueryConstants.T_SYS_USER_ROLE + " ur"
                        + " JOIN " + AiQueryConstants.T_SYS_ROLE + " r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0"
                        + " JOIN " + AiQueryConstants.T_SYS_USER + " u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String code = rs.getString("ROLE_CODE");
                    String uid = rs.getString("USER_ID");
                    if (StringUtils.hasText(code) && StringUtils.hasText(uid)) {
                        map.computeIfAbsent(code, k -> new LinkedHashSet<>()).add(uid);
                    }
                });
        return map;
    }

    /** modelId -> 有 GENERATE 表级权限的用户ID */
    private Map<String, Set<String>> loadGenerateUsersByModel() {
        Map<String, Set<String>> map = new HashMap<>();
        jdbcTemplate.query("SELECT rm.MODEL_ID AS MODEL_ID, ur.USER_ID AS USER_ID"
                        + " FROM " + AiQueryConstants.T_SYS_ROLE_MODEL_PERMISSION + " rm"
                        + " JOIN " + AiQueryConstants.T_SYS_USER_ROLE + " ur ON ur.ROLE_ID = rm.ROLE_ID"
                        + " JOIN " + AiQueryConstants.T_SYS_ROLE + " r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0"
                        + " JOIN " + AiQueryConstants.T_SYS_USER + " u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0"
                        + " WHERE rm.STATUS = 1 AND rm.DELETED = 0 AND rm.ACTION = 'GENERATE'",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String model = rs.getString("MODEL_ID");
                    String uid = rs.getString("USER_ID");
                    if (StringUtils.hasText(model) && StringUtils.hasText(uid)) {
                        map.computeIfAbsent(model, k -> new LinkedHashSet<>()).add(uid);
                    }
                });
        return map;
    }

    private Map<String, String> loadUserNames() {
        Map<String, String> map = new HashMap<>();
        jdbcTemplate.query("SELECT ID, REAL_NAME, USERNAME FROM " + AiQueryConstants.T_SYS_USER + " WHERE DELETED = 0 AND STATUS = 1",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String real = rs.getString("REAL_NAME");
                    map.put(rs.getString("ID"),
                            StringUtils.hasText(real) ? real : rs.getString("USERNAME"));
                });
        return map;
    }

    // ==================== 内部结构 ====================

    private static String statusLabel(String s) {
        if (s == null) return "—";
        switch (s) {
            case "COMPLETED": return "已完成";
            case "OPERATING": return "经办中";
            case "REVIEWING": return "审批中";
            case "PARTIAL": return "部分完成";
            case "FAILED": return "生成失败";
            default: return "未开始";
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static class ModuleRow {
        String id;
        String code;
        String name;
        String regulator;
        String cycle;
        String deadline;
        String respRole;
    }

    private static class ModelRow {
        String id;
        String moduleId;
        String name;
    }

    private static class WfState {
        String status;
        String nodeCode;
    }

    private static class TaskStat {
        int pending;
        int overdue;
    }
}
