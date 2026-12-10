package com.bank.report.system.workflow.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.workflow.dto.ApprovalRequest;
import com.bank.report.system.workflow.dto.DelegateSaveRequest;
import com.bank.report.system.workflow.dto.TaskQuery;
import com.bank.report.system.workflow.dto.WorkflowTaskVO;
import com.bank.report.system.workflow.entity.*;
import com.bank.report.system.workflow.event.WorkflowCompletedEvent;
import com.bank.report.system.workflow.mapper.*;
import com.bank.report.system.workflow.service.WfInstanceService;
import com.bank.report.system.workflow.service.WfTaskService;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.system.workflow.service.ReportGenerationTodoService;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.mapper.ReportBatchMapper;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.report.util.ReportPeriod;
import com.bank.report.common.api.auth.ModelPermissionChecker;
import com.bank.report.common.api.auth.SysLookupApi;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class WfTaskServiceImpl extends ServiceImpl<WfTaskMapper, WfTask> implements WfTaskService {

    @Autowired private WfInstanceMapper instanceMapper;
    @Autowired private WfNodeMapper nodeMapper;
    @Autowired private WfOpinionMapper opinionMapper;
    @Autowired private WfHistoryMapper historyMapper;
    @Autowired private WfDelegateMapper delegateMapper;
    @Autowired private WfInstanceServiceImpl instanceService;
    @Autowired private ReportBatchMapper reportBatchMapper;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private ReportGenerationTodoService todoService;
    @Autowired private ModelPermissionChecker modelPermissionService;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private SysLookupApi sysLookupApi;
    @Autowired private SysReportGenerationMapper generationMapper;

    /** 请求内机构名称缓存，避免逐行查库 */
    private Map<String, String> orgNameCache;

    @Override
    public PageResult<WorkflowTaskVO> page(TaskQuery query) {
        LoginUser user = currentUser();
        orgNameCache = new HashMap<>();
        QueryWrapper<WfTask> w = new QueryWrapper<>();
        w.eq("ASSIGNEE_ID", user.getUserId());
        if (StringUtils.hasText(query.getStatus())) {
            w.eq("STATUS", query.getStatus());
        } else {
            // 已办：排除仍在处理中的任务
            w.ne("STATUS", "PENDING");
        }
        if (StringUtils.hasText(query.getNodeName())) w.like("NODE_NAME", query.getNodeName());
        // 数据经办 = 首节点（经办确认）；数据审核 = 其余审批节点
        if ("OPERATE".equalsIgnoreCase(query.getStage())) {
            w.eq("NODE_CODE", ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE);
        } else if ("REVIEW".equalsIgnoreCase(query.getStage())) {
            w.ne("NODE_CODE", ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE);
        }
        w.orderByDesc("CREATE_TIME");

        List<WfTask> tasks = list(w);
        int pageSize = query.getPageSize() == null || query.getPageSize() <= 0 ? 10 : query.getPageSize();
        int pageNum = query.getPageNum() == null || query.getPageNum() <= 0 ? 1 : query.getPageNum();
        if (tasks.isEmpty()) return new PageResult<>(Collections.emptyList(), 0, pageSize, pageNum);

        // 批量装配流程实例 / 报表 / 机构，避免逐行查询
        Set<String> instanceIds = new LinkedHashSet<>();
        for (WfTask t : tasks) if (StringUtils.hasText(t.getInstanceId())) instanceIds.add(t.getInstanceId());
        Map<String, WfInstance> instances = new HashMap<>();
        if (!instanceIds.isEmpty()) {
            List<WfInstance> list = instanceMapper.selectBatchIds(instanceIds);
            if (list != null) for (WfInstance i : list) instances.put(i.getId(), i);
        }

        Set<String> modelIds = new LinkedHashSet<>();
        Set<String> batchIds = new LinkedHashSet<>();
        for (WfInstance i : instances.values()) {
            if ("REPORT_GENERATION".equals(i.getBizType())) {
                String mid = extractModelId(i.getBizId());
                if (StringUtils.hasText(mid)) modelIds.add(mid);
            } else if ("REPORT_BATCH".equals(i.getBizType()) && StringUtils.hasText(i.getBizId())) {
                batchIds.add(i.getBizId());
            }
        }
        Map<String, MetaLookupApi.ModelBrief> models = metaLookupApi.models(new ArrayList<>(modelIds));
        Map<String, ReportBatch> batches = new HashMap<>();
        if (!batchIds.isEmpty()) {
            List<ReportBatch> list = reportBatchMapper.selectBatchIds(batchIds);
            if (list != null) for (ReportBatch b : list) batches.put(b.getId(), b);
        }

        // 批量装配校验状态（模型 + 期次）
        Map<String, String> validationStatus = new HashMap<>();
        List<SysReportGeneration> gens = generationMapper.selectList(new QueryWrapper<SysReportGeneration>()
                .eq("DELETED", 0).isNotNull("VALIDATION_STATUS"));
        if (gens != null) {
            for (SysReportGeneration g : gens) {
                if (StringUtils.hasText(g.getModelId()) && StringUtils.hasText(g.getPeriod())) {
                    validationStatus.put(g.getModelId() + "|" + g.getPeriod(), g.getValidationStatus());
                }
            }
        }

        List<WorkflowTaskVO> all = new ArrayList<>();
        for (WfTask t : tasks) {
            WfInstance inst = instances.get(t.getInstanceId());
            WorkflowTaskVO vo = toVO(t, inst, models, batches);
            if (StringUtils.hasText(vo.getModelId()) && StringUtils.hasText(vo.getPeriod())) {
                vo.setValidationStatus(validationStatus.getOrDefault(
                        vo.getModelId() + "|" + vo.getPeriod(), "NOT_CHECKED"));
            } else {
                vo.setValidationStatus("NOT_CHECKED");
            }
            if (match(query, vo)) all.add(vo);
        }

        int total = all.size();
        int from = Math.min((pageNum - 1) * pageSize, total);
        int to = Math.min(from + pageSize, total);
        List<WorkflowTaskVO> records = new ArrayList<>(all.subList(from, to));
        return new PageResult<>(records, total, pageSize, pageNum);
    }

    /** 任务 + 实例 → 列表视图 */
    private WorkflowTaskVO toVO(WfTask t, WfInstance inst, Map<String, MetaLookupApi.ModelBrief> models, Map<String, ReportBatch> batches) {
        WorkflowTaskVO vo = new WorkflowTaskVO();
        vo.setId(t.getId());
        vo.setInstanceId(t.getInstanceId());
        vo.setNodeId(t.getNodeId());
        vo.setNodeCode(t.getNodeCode());
        vo.setNodeName(t.getNodeName());
        vo.setAssigneeId(t.getAssigneeId());
        vo.setAssigneeName(t.getAssigneeName());
        vo.setStatus(t.getStatus());
        vo.setOpinion(t.getOpinion());
        vo.setCreateTime(t.getCreateTime());
        vo.setApproveTime(t.getApproveTime());
        vo.setSortNo(t.getSortNo());
        vo.setCanDelete(ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE.equals(t.getNodeCode())
                && "PENDING".equals(t.getStatus()));
        if (inst == null) return vo;
        vo.setInstanceTitle(inst.getTitle());
        vo.setInstanceStatus(inst.getStatus());
        if ("REPORT_GENERATION".equals(inst.getBizType())) {
            vo.setModelId(extractModelId(inst.getBizId()));
            vo.setPeriod(extractPeriod(inst.getBizId()));
            MetaLookupApi.ModelBrief m = vo.getModelId() == null ? null : models.get(vo.getModelId());
            if (m != null) {
                vo.setModelName(m.getModelName());
                vo.setModuleId(m.getModuleId());
            }
        } else if ("REPORT_BATCH".equals(inst.getBizType())) {
            ReportBatch b = batches.get(inst.getBizId());
            if (b != null) {
                vo.setModuleId(b.getModuleId());
                vo.setPeriod(b.getPeriod());
                vo.setModelName(inst.getTitle());
            }
        }
        vo.setOrgId(inst.getOrgId());
        vo.setOrgName(resolveOrgName(inst));
        return vo;
    }

    /** 机构：优先实例上的机构，其次发起人所属机构 */
    private String resolveOrgName(WfInstance inst) {
        if (orgNameCache == null) orgNameCache = new HashMap<>();
        String orgId = inst.getOrgId();
        if (!StringUtils.hasText(orgId) && StringUtils.hasText(inst.getInitiatorId())) {
            orgId = sysLookupApi.userOrgIds(
                    Collections.singletonList(inst.getInitiatorId())).get(inst.getInitiatorId());
        }
        if (!StringUtils.hasText(orgId)) return null;
        if (orgNameCache.containsKey(orgId)) return orgNameCache.get(orgId);
        String name = sysLookupApi.orgNames(Collections.singletonList(orgId)).get(orgId);
        orgNameCache.put(orgId, name);
        return name;
    }

    /** 报表名称 / 期数范围 / 机构 / 模块 过滤 */
    private boolean match(TaskQuery q, WorkflowTaskVO vo) {
        if (StringUtils.hasText(q.getModuleId()) && !q.getModuleId().equals(vo.getModuleId())) return false;
        if (StringUtils.hasText(q.getModelName())) {
            String kw = q.getModelName().trim();
            String name = vo.getModelName() != null ? vo.getModelName() : vo.getInstanceTitle();
            if (name == null || !name.contains(kw)) return false;
        }
        if (StringUtils.hasText(q.getPeriodStart()) || StringUtils.hasText(q.getPeriodEnd())) {
            String period = normalize(vo.getPeriod());
            if (period == null) return false;
            if (StringUtils.hasText(q.getPeriodStart()) && period.compareTo(normalize(q.getPeriodStart())) < 0) return false;
            if (StringUtils.hasText(q.getPeriodEnd()) && period.compareTo(normalize(q.getPeriodEnd())) > 0) return false;
        }
        if (StringUtils.hasText(q.getOrgName())) {
            if (vo.getOrgName() == null || !vo.getOrgName().contains(q.getOrgName().trim())) return false;
        }
        return true;
    }

    private String normalize(String period) {
        if (!StringUtils.hasText(period)) return null;
        try {
            return ReportPeriod.normalizePeriod(period.trim());
        } catch (Exception e) {
            return period.trim();
        }
    }

    /** BIZ_ID = 模型ID|期数 */
    private String extractPeriod(String bizId) {
        if (!StringUtils.hasText(bizId) || !bizId.contains("|")) return null;
        String[] parts = bizId.split("\\|", 2);
        return parts.length > 1 ? parts[1] : null;
    }

    @Override
    public void approve(ApprovalRequest request) {
        LoginUser user = currentUser();
        WfTask task = getById(request.getTaskId());
        if (task == null) throw new BusinessException(ResultCode.PARAM_ERROR, "审批任务不存在");
        if (!"PENDING".equals(task.getStatus())) throw new BusinessException(ResultCode.PARAM_ERROR, "该任务已处理");
        if (!user.isSuperAdmin() && !Objects.equals(task.getAssigneeId(), user.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权审批此任务");
        }
        if (!"APPROVE".equals(request.getResult()) && !"REJECT".equals(request.getResult())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "审批结果只能是 APPROVE 或 REJECT");
        }

        task.setStatus("APPROVE".equals(request.getResult()) ? "APPROVED" : "REJECTED");
        task.setOpinion(request.getOpinion());
        task.setApproveTime(LocalDateTime.now());
        updateById(task);

        WfOpinion opinion = new WfOpinion();
        opinion.setInstanceId(task.getInstanceId());
        opinion.setTaskId(task.getId());
        opinion.setNodeCode(task.getNodeCode());
        opinion.setNodeName(task.getNodeName());
        opinion.setApproverId(user.getUserId());
        opinion.setApproverName(user.getRealName());
        opinion.setResult(request.getResult());
        opinion.setOpinion(request.getOpinion());
        opinion.setCreateTime(LocalDateTime.now());
        opinionMapper.insert(opinion);

        WfInstance inst = instanceMapper.selectById(task.getInstanceId());
        if (inst == null || !"RUNNING".equals(inst.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程实例不存在或已结束");
        }
        WfNode node = nodeMapper.selectById(task.getNodeId());
        if (node == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程节点不存在");

        // 数据报送流程的审批节点：校验表级 APPROVE 权限（经办节点由生成人确认，不作此校验）
        if ("REPORT_GENERATION".equals(inst.getBizType())
                && !"REPORT_GENERATION_TODO".equals(task.getNodeCode())
                && !user.isSuperAdmin()) {
            String modelId = extractModelId(inst.getBizId());
            if (!modelPermissionService.has(user.getUserId(), modelId, ModelPermissionChecker.ACTION_APPROVE)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "您没有该报表的审批权限，无法处理此任务");
            }
        }

        instanceService.writeHistory(inst.getId(), node.getNodeCode(), null,
                "APPROVE".equals(request.getResult()) ? "APPROVE" : "REJECT",
                node.getId(), node.getNodeCode(), user.getUserId(), user.getRealName(), request.getOpinion());

        if ("REJECT".equals(request.getResult())) {
            skipPendingTasks(task.getInstanceId(), task.getNodeId());
            String action = node.getRejectAction() == null ? "BACK_TO_START" : node.getRejectAction();
            if ("BACK_TO_PREVIOUS".equals(action) || "SPECIFIED".equals(action)) {
                WfNode target = findTargetNode(node, action);
                if (target != null) {
                    instanceService.createTasks(inst, target);
                    instanceService.writeHistory(inst.getId(), node.getNodeCode(), target.getNodeCode(),
                            "RETURN", target.getId(), target.getNodeCode(),
                            user.getUserId(), user.getRealName(), "驳回至：" + target.getNodeName());
                    return;
                }
            }
            finish(inst, "REJECTED", request.getOpinion(), user.getRealName());
            return;
        }

        // 通过判定：ANY 任一通过 / ALL 全部通过 / RATIO 达到比例
        List<WfTask> nodeTasks = list(new QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", task.getInstanceId()).eq("NODE_ID", task.getNodeId()));
        int approved = 0;
        for (WfTask t : nodeTasks) if ("APPROVED".equals(t.getStatus())) approved++;
        String mode = StringUtils.hasText(node.getApproveMode()) ? node.getApproveMode() : "ANY";
        int ratio = node.getApproveRatio() == null ? 100 : node.getApproveRatio();
        boolean done;
        if ("ALL".equals(mode)) done = approved >= nodeTasks.size();
        else if ("RATIO".equals(mode)) done = nodeTasks.size() > 0 && approved * 100 >= nodeTasks.size() * ratio;
        else done = approved >= 1;
        if (!done) return;

        skipPendingTasks(task.getInstanceId(), task.getNodeId());
        WfNode next = nodeMapper.selectOne(new QueryWrapper<WfNode>()
                .eq("VERSION_ID", inst.getVersionId())
                .gt("SORT_NO", node.getSortNo() == null ? 0 : node.getSortNo())
                .orderByAsc("SORT_NO").last("LIMIT 1"));
        if (next != null) {
            instanceService.createTasks(inst, next);
            instanceService.writeHistory(inst.getId(), node.getNodeCode(), next.getNodeCode(),
                    "NEXT", next.getId(), next.getNodeCode(),
                    user.getUserId(), user.getRealName(), "流转至：" + next.getNodeName());
        } else {
            finish(inst, "APPROVED", request.getOpinion(), user.getRealName());
        }
    }

    @Override
    public Map<String, Object> batchApprove(List<ApprovalRequest> requests) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        int success = 0;
        if (requests != null) {
            for (ApprovalRequest r : requests) {
                try {
                    approve(r);
                    success++;
                } catch (Exception e) {
                    failures.add(e.getMessage() == null ? "审批失败" : e.getMessage());
                }
            }
        }
        result.put("success", success);
        result.put("failed", failures.size());
        result.put("messages", failures);
        return result;
    }

    @Override
    public int deleteTodo(String taskId) {
        return todoService.delete(taskId, currentUser());
    }

    @Override
    public int deleteDone(String taskId) {
        LoginUser user = currentUser();
        WfTask task = getById(taskId);
        if (task == null) throw new BusinessException(ResultCode.PARAM_ERROR, "任务不存在或已删除");
        if ("PENDING".equals(task.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "待处理任务请使用「删除待办」功能");
        }
        if (!user.isSuperAdmin() && !Objects.equals(task.getAssigneeId(), user.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权删除此已办事项");
        }
        String instanceId = task.getInstanceId();
        int count = 0;
        List<WfTask> tasks = list(new QueryWrapper<WfTask>().eq("INSTANCE_ID", instanceId));
        for (WfTask t : tasks) {
            removeById(t.getId());
            count++;
        }
        opinionMapper.delete(new QueryWrapper<WfOpinion>().eq("INSTANCE_ID", instanceId));
        historyMapper.delete(new QueryWrapper<WfHistory>().eq("INSTANCE_ID", instanceId));
        if (StringUtils.hasText(instanceId)) instanceMapper.deleteById(instanceId);
        return count;
    }

    @Override
    public void delegate(DelegateSaveRequest request) {
        LoginUser user = currentUser();
        WfDelegate d = new WfDelegate();
        d.setFromUserId(user.getUserId());
        d.setFromUserName(user.getRealName());
        d.setToUserId(request.getToUserId());
        d.setToUserName(request.getToUserName());
        d.setStartTime(request.getStartTime());
        d.setEndTime(request.getEndTime());
        d.setStatus("ENABLED");
        d.setReason(request.getReason());
        delegateMapper.insert(d);
    }

    @Override
    public List<WfDelegate> delegateList() {
        LoginUser user = currentUser();
        return delegateMapper.selectList(new QueryWrapper<WfDelegate>()
                .eq("FROM_USER_ID", user.getUserId()).orderByDesc("CREATE_TIME"));
    }

    @Override
    public void cancelDelegate(String id) {
        LoginUser user = currentUser();
        WfDelegate d = delegateMapper.selectById(id);
        if (d == null || !Objects.equals(d.getFromUserId(), user.getUserId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "委托记录不存在或无权操作");
        }
        d.setStatus("DISABLED");
        delegateMapper.updateById(d);
    }

    @Override
    public List<String> opinionTemplates() {
        return Arrays.asList(
                "同意，数据准确无误",
                "同意报送",
                "退回修改：请核对数据后重新提交",
                "数据存在差错，需更正后重报",
                "同意，已复核相关凭证"
        );
    }

    private WfNode findTargetNode(WfNode current, String action) {
        int sort = current.getSortNo() == null ? 1 : current.getSortNo();
        if ("SPECIFIED".equals(action) && StringUtils.hasText(current.getRejectNodeCode())) {
            return nodeMapper.selectOne(new QueryWrapper<WfNode>()
                    .eq("VERSION_ID", current.getVersionId())
                    .eq("NODE_CODE", current.getRejectNodeCode()).last("LIMIT 1"));
        }
        return nodeMapper.selectOne(new QueryWrapper<WfNode>()
                .eq("VERSION_ID", current.getVersionId()).lt("SORT_NO", sort)
                .orderByDesc("SORT_NO").last("LIMIT 1"));
    }

    private void skipPendingTasks(String instanceId, String nodeId) {
        List<WfTask> pending = list(new QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", instanceId).eq("NODE_ID", nodeId).eq("STATUS", "PENDING"));
        for (WfTask t : pending) {
            t.setStatus("SKIPPED");
            updateById(t);
        }
    }

    private void finish(WfInstance inst, String result, String opinion, String operatorName) {
        inst.setStatus(result);
        inst.setEndTime(LocalDateTime.now());
        instanceMapper.updateById(inst);
        instanceService.writeHistory(inst.getId(), inst.getCurrentNodeCode(), null,
                "COMPLETE", null, null, null, operatorName, "流程" + ("APPROVED".equals(result) ? "通过" : "驳回"));

        WorkflowCompletedEvent event = new WorkflowCompletedEvent();
        event.setInstanceId(inst.getId());
        event.setBizId(inst.getBizId());
        event.setBizType(inst.getBizType());
        event.setResult(result);
        event.setOpinion(opinion);
        event.setOperatorName(operatorName);
        eventPublisher.publishEvent(event);
    }

    /** 数据报送实例 BIZ_ID = modelId|period */
    private String extractModelId(String bizId) {
        if (bizId == null) return null;
        int idx = bizId.indexOf('|');
        return idx > 0 ? bizId.substring(0, idx) : null;
    }

    private LoginUser currentUser() {
        LoginUser user = UserContext.get();
        if (user == null) throw new BusinessException(ResultCode.UNAUTHORIZED);
        return user;
    }
}
