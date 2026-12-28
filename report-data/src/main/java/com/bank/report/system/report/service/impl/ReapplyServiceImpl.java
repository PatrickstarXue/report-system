package com.bank.report.system.report.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.api.model.SysOrg;
import com.bank.report.common.api.model.SysUser;
import com.bank.report.common.api.auth.SysLookupApi;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.system.report.dto.ReapplyQuery;
import com.bank.report.system.report.dto.ReapplyVO;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.report.service.ReapplyService;
import com.bank.report.system.workflow.entity.WfInstance;
import com.bank.report.system.workflow.entity.WfTask;
import com.bank.report.system.workflow.mapper.WfInstanceMapper;
import com.bank.report.system.workflow.mapper.WfTaskMapper;
import com.bank.report.system.workflow.service.ReportGenerationTodoService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReapplyServiceImpl implements ReapplyService {

    @Autowired private SysReportGenerationMapper generationMapper;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private WfInstanceMapper instanceMapper;
    @Autowired private WfTaskMapper taskMapper;
    @Autowired private SysLookupApi sysLookupApi;
    @Autowired private ReportGenerationTodoService todoService;
    @Autowired private com.bank.report.system.message.service.MessageService messageService;
    @Autowired private com.bank.report.common.api.auth.ModelPermissionChecker modelPermissionService;

    @Override
    public PageResult<ReapplyVO> page(ReapplyQuery query) {
        int pn = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int ps = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 500);
        Page<ReapplyVO> page = new Page<>(pn, ps);
        if (!StringUtils.hasText(query.getModuleId())) return PageResult.of(page);

        List<SysReportGeneration> gens = generationMapper.selectList(new QueryWrapper<SysReportGeneration>()
                .eq("MODULE_ID", query.getModuleId()).eq("DELETED", 0).orderByDesc("PERIOD"));
        if (gens == null || gens.isEmpty()) return PageResult.of(page);

        Map<String, MetaLookupApi.ModelBrief> models = metaLookupApi.allModels().stream()
                .collect(Collectors.toMap(MetaLookupApi.ModelBrief::getId, Function.identity(), (a, b) -> a));
        Set<String> bizIds = new LinkedHashSet<>();
        for (SysReportGeneration g : gens) bizIds.add(g.getModelId() + "|" + g.getPeriod());
        Map<String, WfInstance> instByBiz = new HashMap<>();
        List<WfInstance> instances = instanceMapper.selectList(new QueryWrapper<WfInstance>()
                .eq("BIZ_TYPE", ReportGenerationTodoService.BIZ_TYPE).in("BIZ_ID", bizIds));
        if (instances != null) {
            for (WfInstance i : instances) {
                WfInstance prev = instByBiz.get(i.getBizId());
                // 同一模型+期次可能有多轮实例，保留最新一轮（ID 雪花递增）
                if (prev == null || (i.getId() != null && i.getId().compareTo(prev.getId()) > 0)) {
                    instByBiz.put(i.getBizId(), i);
                }
            }
        }
        Map<String, WfTask> taskByInst = new HashMap<>();
        if (!instByBiz.isEmpty()) {
            List<WfTask> tasks = taskMapper.selectList(new QueryWrapper<WfTask>()
                    .in("INSTANCE_ID", instByBiz.values().stream().map(WfInstance::getId).collect(Collectors.toList()))
                    .orderByDesc("CREATE_TIME"));
            if (tasks != null) {
                for (WfTask t : tasks) taskByInst.putIfAbsent(t.getInstanceId(), t);
            }
        }
        Set<String> orgIds = new LinkedHashSet<>();
        Set<String> operatorIds = new LinkedHashSet<>();
        for (SysReportGeneration g : gens) {
            if (StringUtils.hasText(g.getOperatorId())) operatorIds.add(g.getOperatorId());
            WfInstance inst = instByBiz.get(g.getModelId() + "|" + g.getPeriod());
            if (inst != null && StringUtils.hasText(inst.getOrgId())) orgIds.add(inst.getOrgId());
        }
        Map<String, String> userOrg = operatorIds.isEmpty() ? Collections.emptyMap()
                : sysLookupApi.userOrgIds(new ArrayList<>(operatorIds));
        for (String orgId : userOrg.values()) if (StringUtils.hasText(orgId)) orgIds.add(orgId);
        Map<String, String> orgNames = sysLookupApi.orgNames(new ArrayList<>(orgIds));

        List<ReapplyVO> all = new ArrayList<>();
        for (SysReportGeneration g : gens) {
            MetaLookupApi.ModelBrief model = models.get(g.getModelId());
            if (model == null) continue;
            ReapplyVO vo = new ReapplyVO();
            vo.setModelId(g.getModelId());
            vo.setModelName(model.getModelName());
            vo.setPeriod(g.getPeriod());
            int round = g.getTodoRound() == null ? 0 : g.getTodoRound();
            vo.setTodoRound(round);
            vo.setReportType(round > 1 ? "REPEAT" : "INITIAL");
            WfInstance inst = instByBiz.get(g.getModelId() + "|" + g.getPeriod());
            // 仅在流程结束后展示：流程仍在审批中(RUNNING)的不进入重报列表
            if (inst != null && "RUNNING".equals(inst.getStatus())) continue;
            WfTask task = inst == null ? null : taskByInst.get(inst.getId());
            vo.setInstanceId(inst == null ? null : inst.getId());
            vo.setTaskId(task == null ? null : task.getId());
            vo.setStatus(task == null ? null : task.getStatus());
            vo.setCreateTime(task == null ? g.getCreateTime() : task.getCreateTime());
            String orgId = inst == null ? null : inst.getOrgId();
            if (!StringUtils.hasText(orgId)) orgId = userOrg.get(g.getOperatorId());
            vo.setOrgId(orgId);
            vo.setOrgName(orgNames.get(orgId));
            if (!match(vo, query)) continue;
            all.add(vo);
        }
        long from = Math.max(0L, (long) (pn - 1) * ps);
        long to = Math.min((long) all.size(), from + ps);
        page.setTotal(all.size());
        page.setRecords(from >= all.size() ? Collections.emptyList() : all.subList((int) from, (int) to));
        return PageResult.of(page);
    }

    @Override
    public int reapply(String modelId, String period) {
        MetaLookupApi.ModelBrief model = metaLookupApi.model(modelId);
        if (model == null) throw new BusinessException(ResultCode.PARAM_ERROR, "报表不存在");
        MetaLookupApi.ModuleBrief module = metaLookupApi.module(model.getModuleId());
        if (module == null) throw new BusinessException(ResultCode.PARAM_ERROR, "报送模块不存在");
        LoginUser user = UserContext.get();
        if (user == null) throw new BusinessException(ResultCode.FORBIDDEN, "请先登录");
        // 经办人取原报表生成记录的 operatorId（谁报送谁知道数据），而非当前发起重报的人；
        // 这样 admin 代发起重报时，待办仍回到原经办人（如 PBAMER）
        String operatorId = user.getUserId();
        String operatorName = user.getRealName();
        List<SysReportGeneration> gens = generationMapper.selectList(new QueryWrapper<SysReportGeneration>()
                .eq("MODEL_ID", modelId).eq("PERIOD", period).eq("DELETED", 0)
                .orderByDesc("CREATE_TIME"));
        if (gens != null) {
            for (SysReportGeneration g : gens) {
                if (StringUtils.hasText(g.getOperatorId())) {
                    operatorId = g.getOperatorId();
                    operatorName = StringUtils.hasText(g.getOperatorName()) ? g.getOperatorName() : g.getOperatorId();
                    break;
                }
            }
        }
        todoService.deleteHandled(modelId, period, user);
        int created = todoService.create(module.getId(), module.getModuleCode(), modelId,
                model.getModelName(), period, operatorId, operatorName);
        // 重报提醒：通知原经办人与所有审批人
        try {
            String title = "重报提醒：" + model.getModelName();
            String content = "期次 " + period + " 已被申请重报，请关注新的报送流程";
            String bizId = modelId + "|" + period;
            String link = "/workflow/task?tab=todo&moduleId=" + module.getId();
            messageService.push(operatorId, operatorName, "REAPPLY", title, content, bizId, link,
                    module.getId(), module.getModuleName());
            java.util.Set<String> approvers = modelPermissionService.approverUserIds(modelId);
            messageService.pushMany(approvers, "REAPPLY", title, content, bizId, link,
                    module.getId(), module.getModuleName());
        } catch (Exception me) { /* 消息推送失败不影响重报主流程 */ }
        return created;
    }

    private boolean match(ReapplyVO vo, ReapplyQuery q) {
        if (StringUtils.hasText(q.getModelName()) && !nullToEmpty(vo.getModelName()).contains(q.getModelName())) return false;
        if (StringUtils.hasText(q.getOrgName()) && !nullToEmpty(vo.getOrgName()).contains(q.getOrgName())) return false;
        if (StringUtils.hasText(q.getReportType()) && !q.getReportType().equals(vo.getReportType())) return false;
        if (StringUtils.hasText(q.getPeriodStart()) && vo.getPeriod().compareTo(q.getPeriodStart()) < 0) return false;
        if (StringUtils.hasText(q.getPeriodEnd()) && vo.getPeriod().compareTo(q.getPeriodEnd()) > 0) return false;
        return true;
    }

    private String nullToEmpty(String s) { return s == null ? "" : s; }
}
