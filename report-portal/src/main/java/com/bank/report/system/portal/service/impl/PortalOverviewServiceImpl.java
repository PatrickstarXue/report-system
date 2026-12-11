package com.bank.report.system.portal.service.impl;

import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.portal.dto.PortalOverviewVO;
import com.bank.report.system.portal.service.PortalOverviewService;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/** 报送全景：一次批量装配模块信息、责任人员、当期进度，避免逐模型 N+1 查询 */
@Service
public class PortalOverviewServiceImpl implements PortalOverviewService {

    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    public PortalOverviewVO overview() {
        PortalOverviewVO vo = new PortalOverviewVO();
        List<MetaLookupApi.ModuleBrief> modules = metaLookupApi.enabledModules();
        if (CollectionUtils.isEmpty(modules)) return vo;

        List<MetaLookupApi.ModelBrief> allModels = metaLookupApi.allModels();
        Map<String, List<MetaLookupApi.ModelBrief>> modelsByModule = allModels.stream()
                .filter(m -> StringUtils.hasText(m.getModuleId()))
                .collect(Collectors.groupingBy(MetaLookupApi.ModelBrief::getModuleId));

        // 一次取全部用户，一次取全部表级权限，避免逐模型查库
        // 联系方式仅超管可见完整，其他用户脱敏（最小知悉原则）
        LoginUser current = UserContext.get();
        boolean fullContact = current != null && current.isSuperAdmin();
        Map<String, PortalOverviewVO.PersonVO> users = loadUsers(fullContact);
        Map<String, Map<String, Set<String>>> actionUsersByModel = loadModelActionUsers();
        Map<String, Set<String>> roleUsers = loadRoleUsers();

        // 当期进度：一次取全部生成记录 + 流程实例，按 modelId|period 索引
        Map<String, String> genStatusByKey = loadGenerationStatus();
        Map<String, WfState> wfByKey = loadWorkflowState();

        LocalDate today = LocalDate.now();
        for (MetaLookupApi.ModuleBrief module : modules) {
            PortalOverviewVO.ModuleVO m = toModule(module, modelsByModule.get(module.getId()), today);
            String period = m.getPeriod();
            for (MetaLookupApi.ModelBrief model : modelsByModule.getOrDefault(module.getId(), Collections.emptyList())) {
                String key = model.getId() + "|" + period;
                WfState wf = wfByKey.get(key);
                String gen = genStatusByKey.get(key);
                classify(m, wf, gen);
            }
            // 经办人 FILL / 审批人 APPROVE / 负责人回退 GENERATE：模块下所有模型并集
            Set<String> generateUsers = new LinkedHashSet<>();
            for (MetaLookupApi.ModelBrief model : modelsByModule.getOrDefault(module.getId(), Collections.emptyList())) {
                Map<String, Set<String>> byAction = actionUsersByModel.get(model.getId());
                if (byAction == null) continue;
                for (String uid : byAction.getOrDefault("FILL", Collections.emptySet())) addPerson(m.getFillers(), uid, users);
                for (String uid : byAction.getOrDefault("APPROVE", Collections.emptySet())) addPerson(m.getApprovers(), uid, users);
                generateUsers.addAll(byAction.getOrDefault("GENERATE", Collections.emptySet()));
            }
            // 责任角色 -> 负责人（去重）；角色编码匹配不到时回退到有 GENERATE 权限的用户
            if (StringUtils.hasText(module.getRespRole())) {
                for (String roleCode : module.getRespRole().split("[,，;；\\s]+")) {
                    if (!StringUtils.hasText(roleCode)) continue;
                    for (String uid : roleUsers.getOrDefault(roleCode, Collections.emptySet())) {
                        addPerson(m.getOwners(), uid, users);
                    }
                }
            }
            if (m.getOwners().isEmpty()) {
                for (String uid : generateUsers) addPerson(m.getOwners(), uid, users);
            }
            // 责任部门：负责人所在部门（去重）；负责人为空时回退经办人所在部门
            m.getDeptNames().addAll(deptNamesOf(m.getOwners().isEmpty() ? m.getFillers() : m.getOwners()));
            finalizeStatus(m);
            vo.getModules().add(m);
        }
        summarize(vo);
        return vo;
    }

    private PortalOverviewVO.ModuleVO toModule(MetaLookupApi.ModuleBrief module, List<MetaLookupApi.ModelBrief> models, LocalDate today) {
        PortalOverviewVO.ModuleVO m = new PortalOverviewVO.ModuleVO();
        m.setModuleId(module.getId());
        m.setModuleCode(module.getModuleCode());
        m.setModuleName(module.getModuleName());
        m.setRegulator(module.getRegulator());
        m.setRegulatorLabel(normalizeRegulator(module.getRegulator()));
        m.setReportCycle(module.getReportCycle());
        m.setCycleLabel(com.bank.report.system.report.util.ReportPeriod.cycleLabel(module.getReportCycle()));
        m.setDeadline(module.getDeadline());
        m.setRespRole(module.getRespRole());
        m.setRemark(module.getRemark());
        m.setPeriod(periodOf(today, module.getReportCycle()));
        List<String> names = models == null ? Collections.emptyList() : models.stream()
                .map(MetaLookupApi.ModelBrief::getModelName).filter(StringUtils::hasText).collect(Collectors.toList());
        m.setModelNames(names);
        m.setModelCount(models == null ? 0 : models.size());
        return m;
    }

    /** 按节点判定单张表进度：生成后进入经办，经办通过进入审批，流程结束为已完成 */
    private void classify(PortalOverviewVO.ModuleVO m, WfState wf, String gen) {
        if (wf != null && "APPROVED".equals(wf.status)) { m.setCompletedCount(m.getCompletedCount() + 1); return; }
        if (wf != null && "RUNNING".equals(wf.status)) {
            if (com.bank.report.system.workflow.service.impl.ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE.equals(wf.nodeCode)) {
                m.setOperatingCount(m.getOperatingCount() + 1);
            } else {
                m.setReviewingCount(m.getReviewingCount() + 1);
            }
            return;
        }
        if ("FAILED".equals(gen)) { m.setFailedCount(m.getFailedCount() + 1); return; }
        if ("COMPLETED".equals(gen)) { m.setGeneratedCount(m.getGeneratedCount() + 1); return; }
        // REJECTED/CANCELED 视为生成中待重报，纳入进行中
        if (wf != null) { m.setGeneratedCount(m.getGeneratedCount() + 1); return; }
    }

    private void finalizeStatus(PortalOverviewVO.ModuleVO m) {
        int total = m.getModelCount();
        String status;
        if (total == 0) status = "NOT_STARTED";
        else if (m.getOperatingCount() > 0) status = "OPERATING";
        else if (m.getReviewingCount() > 0) status = "REVIEWING";
        else if (m.getFailedCount() > 0) status = "FAILED";
        else if (m.getCompletedCount() == total) status = "COMPLETED";
        else if (m.getGeneratedCount() > 0) status = "PARTIAL";
        else status = "NOT_STARTED";
        m.setStatus(status);
        m.setStatusLabel(statusLabel(status));
    }

    private void summarize(PortalOverviewVO vo) {
        PortalOverviewVO.StatsVO s = vo.getStats();
        s.setModuleCount(vo.getModules().size());
        s.setModelCount(vo.getModules().stream().mapToInt(PortalOverviewVO.ModuleVO::getModelCount).sum());
        for (PortalOverviewVO.ModuleVO m : vo.getModules()) {
            if ("COMPLETED".equals(m.getStatus())) s.setCompletedModules(s.getCompletedModules() + 1);
            else if ("NOT_STARTED".equals(m.getStatus())) s.setNotStartedModules(s.getNotStartedModules() + 1);
            else s.setActiveModules(s.getActiveModules() + 1);
        }
    }

    private void addPerson(List<PortalOverviewVO.PersonVO> target, String userId, Map<String, PortalOverviewVO.PersonVO> users) {
        PortalOverviewVO.PersonVO p = users.get(userId);
        if (p == null || target.stream().anyMatch(x -> userId.equals(x.getUserId()))) return;
        target.add(p);
    }

    /** 人员所在部门名称（去重、保持顺序） */
    private List<String> deptNamesOf(List<PortalOverviewVO.PersonVO> people) {
        Set<String> names = new LinkedHashSet<>();
        for (PortalOverviewVO.PersonVO p : people) {
            if (StringUtils.hasText(p.getOrgName())) names.add(p.getOrgName());
        }
        return new ArrayList<>(names);
    }

    private Map<String, PortalOverviewVO.PersonVO> loadUsers(boolean fullContact) {
        Map<String, PortalOverviewVO.PersonVO> map = new HashMap<>();
        jdbcTemplate.query("SELECT u.ID AS ID, u.REAL_NAME AS REAL_NAME, u.USERNAME AS USERNAME,"
                        + " u.MOBILE AS MOBILE, u.EMAIL AS EMAIL, u.ORG_ID AS ORG_ID, o.ORG_NAME AS ORG_NAME"
                        + " FROM SYS_USER u LEFT JOIN SYS_ORG o ON o.ID = u.ORG_ID AND o.DELETED = 0"
                        + " WHERE u.DELETED = 0 AND u.STATUS = 1",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    PortalOverviewVO.PersonVO p = new PortalOverviewVO.PersonVO();
                    p.setUserId(rs.getString("ID"));
                    String real = rs.getString("REAL_NAME");
                    p.setName(StringUtils.hasText(real) ? real : rs.getString("USERNAME"));
                    p.setMobile(maskContact(trimToNull(rs.getString("MOBILE")), fullContact));
                    p.setEmail(maskContact(trimToNull(rs.getString("EMAIL")), fullContact));
                    p.setOrgId(rs.getString("ORG_ID"));
                    p.setOrgName(trimToNull(rs.getString("ORG_NAME")));
                    map.put(p.getUserId(), p);
                });
        return map;
    }

    /** 联系方式脱敏：超管保留原值，其他用户返回掩码 */
    private static String maskContact(String value, boolean fullContact) {
        if (!StringUtils.hasText(value) || fullContact) return value;
        if (value.contains("@")) {
            int at = value.indexOf('@');
            String name = value.substring(0, at);
            String keep = name.length() <= 2 ? name : name.substring(0, 2);
            return keep + "***" + value.substring(at);
        }
        if (value.length() <= 4) return "****";
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /** modelId -> action -> userIds */
    private Map<String, Map<String, Set<String>>> loadModelActionUsers() {
        Map<String, Map<String, Set<String>>> map = new HashMap<>();
        jdbcTemplate.query("SELECT rm.MODEL_ID AS MODEL_ID, rm.ACTION AS ACTION, ur.USER_ID AS USER_ID "
                        + "FROM SYS_ROLE_MODEL_PERMISSION rm "
                        + "JOIN SYS_USER_ROLE ur ON ur.ROLE_ID = rm.ROLE_ID "
                        + "JOIN SYS_ROLE r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
                        + "JOIN SYS_USER u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0 "
                        + "WHERE rm.STATUS = 1 AND rm.DELETED = 0 AND rm.ACTION IN ('FILL','APPROVE','GENERATE')",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String model = rs.getString("MODEL_ID");
                    String action = rs.getString("ACTION");
                    String uid = rs.getString("USER_ID");
                    if (!StringUtils.hasText(model) || !StringUtils.hasText(action) || !StringUtils.hasText(uid)) return;
                    map.computeIfAbsent(model, k -> new HashMap<>())
                            .computeIfAbsent(action, k -> new LinkedHashSet<>()).add(uid);
                });
        return map;
    }

    /** 角色编码 -> 用户ID */
    private Map<String, Set<String>> loadRoleUsers() {
        Map<String, Set<String>> map = new HashMap<>();
        jdbcTemplate.query("SELECT r.ROLE_CODE AS ROLE_CODE, ur.USER_ID AS USER_ID "
                        + "FROM SYS_USER_ROLE ur "
                        + "JOIN SYS_ROLE r ON r.ID = ur.ROLE_ID AND r.STATUS = 1 AND r.DELETED = 0 "
                        + "JOIN SYS_USER u ON u.ID = ur.USER_ID AND u.STATUS = 1 AND u.DELETED = 0",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String code = rs.getString("ROLE_CODE");
                    String uid = rs.getString("USER_ID");
                    if (StringUtils.hasText(code) && StringUtils.hasText(uid)) {
                        map.computeIfAbsent(code, k -> new LinkedHashSet<>()).add(uid);
                    }
                });
        return map;
    }

    /** modelId|period -> 最新生成状态 */
    private Map<String, String> loadGenerationStatus() {
        Map<String, String> map = new HashMap<>();
        jdbcTemplate.query("SELECT BIZ_ID, STATUS FROM ("
                        + " SELECT MODEL_ID || '|' || PERIOD AS BIZ_ID, STATUS, CREATE_TIME,"
                        + " ROW_NUMBER() OVER (PARTITION BY MODEL_ID, PERIOD ORDER BY CREATE_TIME DESC) RN"
                        + " FROM SYS_REPORT_GENERATION WHERE DELETED = 0) WHERE RN = 1",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    String key = rs.getString("BIZ_ID");
                    if (StringUtils.hasText(key)) map.put(key, rs.getString("STATUS"));
                });
        return map;
    }

    /** modelId|period -> 最新流程实例状态与当前节点 */
    private Map<String, WfState> loadWorkflowState() {
        Map<String, WfState> map = new HashMap<>();
        jdbcTemplate.query("SELECT BIZ_ID, STATUS, CURRENT_NODE_CODE FROM ("
                        + " SELECT BIZ_ID, STATUS, CURRENT_NODE_CODE,"
                        + " ROW_NUMBER() OVER (PARTITION BY BIZ_ID ORDER BY START_TIME DESC) RN"
                        + " FROM SYS_WF_INSTANCE WHERE DELETED = 0 AND BIZ_TYPE = 'REPORT_GENERATION') WHERE RN = 1",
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

    private static class WfState {
        String status;
        String nodeCode;
    }

    private static String statusLabel(String s) {
        if (s == null) return "—";
        switch (s) {
            case "COMPLETED": return "已完成";
            case "OPERATING": return "经办中";
            case "REVIEWING": return "审批中";
            case "PARTIAL": return "部分完成";
            case "FAILED": return "生成失败";
            case "GENERATING": return "生成中";
            default: return "未开始";
        }
    }

    private static String normalizeRegulator(String regulator) {
        if (!StringUtils.hasText(regulator)) return "其他";
        switch (regulator.trim().toUpperCase()) {
            case "NFRA": return "国家金监局";
            case "PBOC": return "中国人民银行";
            case "SAFE": return "国家外汇管理局";
            default: return "系统管理";
        }
    }

    private static String periodOf(LocalDate date, String cycle) {
        String c = cycle == null ? "MONTHLY" : cycle.trim().toUpperCase();
        LocalDate end;
        if ("DAILY".equals(c)) end = date;
        else if ("QUARTERLY".equals(c)) {
            int q = (date.getMonthValue() - 1) / 3;
            end = YearMonth.of(date.getYear(), q * 3 + 3).atEndOfMonth();
        } else if ("YEARLY".equals(c)) end = date.withDayOfYear(date.lengthOfYear());
        else end = date.withDayOfMonth(date.lengthOfMonth());
        return end.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
    }
}
