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
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WfTaskServiceImpl extends ServiceImpl<WfTaskMapper, WfTask> implements WfTaskService {

    private static final Logger log = LoggerFactory.getLogger(WfTaskServiceImpl.class);

    @Autowired private JdbcTemplate jdbcTemplate;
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

    /** 通过代理调用自身方法，确保 @Transactional 生效（batchApprove 逐条事务隔离） */
    @Autowired @Lazy private WfTaskService self;

    @Override
    public PageResult<WorkflowTaskVO> page(TaskQuery query) {
        LoginUser user = currentUser();
        Map<String, String> orgCache = new HashMap<>();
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

        // 批量判定可撤回：我节点已通过 + 实例运行中 + 后续节点无人处理
        Set<String> withdrawable = computeWithdrawable(instanceIds, tasks, instances);

        List<WorkflowTaskVO> all = new ArrayList<>();
        for (WfTask t : tasks) {
            WfInstance inst = instances.get(t.getInstanceId());
            WorkflowTaskVO vo = toVO(t, inst, models, batches, orgCache);
            // 表级权限复核：权限被撤销/从未授权的任务不再显示，避免越权访问；委托任务按原授权人复核
            if (!visibleByModelPermission(user, vo, t)) continue;
            vo.setCanWithdraw(withdrawable.contains(t.getId()));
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

    @Override
    public Map<String, Integer> counts(String moduleId) {
        LoginUser user = currentUser();
        Map<String, Integer> result = new LinkedHashMap<>();
        QueryWrapper<WfTask> base = new QueryWrapper<WfTask>()
                .eq("ASSIGNEE_ID", user.getUserId()).eq("STATUS", "PENDING");
        List<WfTask> pending = list(base);
        if (pending == null || pending.isEmpty()) {
            result.put("total", 0);
            result.put("operate", 0);
            result.put("review", 0);
            return result;
        }
        // 实例→模型→模块 与 表级权限一次装配，列表与角标口径完全一致
        Set<String> instanceIds = pending.stream().map(WfTask::getInstanceId)
                .filter(StringUtils::hasText).collect(Collectors.toSet());
        Map<String, WfInstance> instMap = instanceIds.isEmpty() ? Collections.emptyMap()
                : instanceMapper.selectBatchIds(instanceIds).stream()
                        .collect(Collectors.toMap(WfInstance::getId, Function.identity(), (a, b) -> a));
        Set<String> modelIds = new LinkedHashSet<>();
        Map<String, String> modelOfTask = new HashMap<>();
        for (WfTask t : pending) {
            WfInstance inst = instMap.get(t.getInstanceId());
            if (inst == null || !"REPORT_GENERATION".equals(inst.getBizType())) continue;
            String mid = extractModelId(inst.getBizId());
            if (StringUtils.hasText(mid)) { modelIds.add(mid); modelOfTask.put(t.getId(), mid); }
        }
        Map<String, MetaLookupApi.ModelBrief> models = modelIds.isEmpty() ? Collections.emptyMap()
                : metaLookupApi.models(new ArrayList<>(modelIds));

        int total = 0, operate = 0, review = 0;
        for (WfTask t : pending) {
            String mid = modelOfTask.get(t.getId());
            if (StringUtils.hasText(mid)) {
                String action = ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE.equals(t.getNodeCode())
                        ? ModelPermissionChecker.ACTION_FILL : ModelPermissionChecker.ACTION_APPROVE;
                String permUserId = StringUtils.hasText(t.getDelegateFrom()) ? t.getDelegateFrom() : user.getUserId();
                if (!modelPermissionService.has(permUserId, mid, action)) continue;
            }
            if (StringUtils.hasText(moduleId)) {
                MetaLookupApi.ModelBrief m = mid == null ? null : models.get(mid);
                if (m == null || !moduleId.equals(m.getModuleId())) continue;
            }
            total++;
            if (ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE.equals(t.getNodeCode())) operate++;
            else review++;
        }
        result.put("total", total);
        result.put("operate", operate);
        result.put("review", review);
        return result;
    }

    /** 批量计算可撤回任务ID：我节点已通过、实例运行中、且后续节点尚无人处理 */
    private Set<String> computeWithdrawable(Set<String> instanceIds, List<WfTask> pageTasks,
                                            Map<String, WfInstance> instances) {
        Set<String> result = new HashSet<>();
        if (instanceIds.isEmpty()) return result;
        Map<String, List<WfTask>> byInstance = new HashMap<>();
        for (WfTask t : list(new QueryWrapper<WfTask>().in("INSTANCE_ID", instanceIds))) {
            byInstance.computeIfAbsent(t.getInstanceId(), k -> new ArrayList<>()).add(t);
        }
        for (WfTask mine : pageTasks) {
            if (!"APPROVED".equals(mine.getStatus())) continue;
            WfInstance inst = instances.get(mine.getInstanceId());
            if (inst == null || !"RUNNING".equals(inst.getStatus())) continue;
            int mySort = mine.getSortNo() == null ? 0 : mine.getSortNo();
            boolean laterHandled = false;
            for (WfTask t : byInstance.getOrDefault(mine.getInstanceId(), Collections.emptyList())) {
                int sort = t.getSortNo() == null ? 0 : t.getSortNo();
                if (sort > mySort && ("APPROVED".equals(t.getStatus()) || "REJECTED".equals(t.getStatus()))) {
                    laterHandled = true;
                    break;
                }
            }
            if (!laterHandled) result.add(mine.getId());
        }
        return result;
    }

    /** 任务 + 实例 → 列表视图 */
    private WorkflowTaskVO toVO(WfTask t, WfInstance inst, Map<String, MetaLookupApi.ModelBrief> models, Map<String, ReportBatch> batches,
                               Map<String, String> orgCache) {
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
        vo.setOrgName(resolveOrgName(inst, orgCache));
        return vo;
    }

    /** 机构：优先实例上的机构，其次发起人所属机构（请求内局部缓存，避免单例字段并发串扰） */
    private String resolveOrgName(WfInstance inst, Map<String, String> orgCache) {
        String orgId = inst.getOrgId();
        if (!StringUtils.hasText(orgId) && StringUtils.hasText(inst.getInitiatorId())) {
            orgId = sysLookupApi.userOrgIds(
                    Collections.singletonList(inst.getInitiatorId())).get(inst.getInitiatorId());
        }
        if (!StringUtils.hasText(orgId)) return null;
        if (orgCache.containsKey(orgId)) return orgCache.get(orgId);
        String name = sysLookupApi.orgNames(Collections.singletonList(orgId)).get(orgId);
        orgCache.put(orgId, name);
        return name;
    }

    /**
     * 表级权限复核：报表生成类任务按节点类型要求 FILL（经办）/ APPROVE（审批），
     * 权限被撤销或从未授权的任务不再显示；非报表生成任务（如批次任务）不受此约束。
     */
    private boolean visibleByModelPermission(LoginUser user, WorkflowTaskVO vo, WfTask task) {
        if (vo == null || user == null) return true;
        if (!StringUtils.hasText(vo.getModelId())) return true;
        String action = ModuleWfConfigServiceImpl.OPERATOR_NODE_CODE.equals(vo.getNodeCode())
                ? ModelPermissionChecker.ACTION_FILL : ModelPermissionChecker.ACTION_APPROVE;
        // 委托任务：按 delegate_from 记录的原始授权人复核表级权限，避免受托人无权限导致待办隐藏
        String permUserId = task != null && StringUtils.hasText(task.getDelegateFrom())
                ? task.getDelegateFrom() : user.getUserId();
        return modelPermissionService.has(permUserId, vo.getModelId(), action);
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
    @Transactional(rollbackFor = Exception.class)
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

        WfInstance inst = instanceMapper.selectById(task.getInstanceId());
        if (inst == null || !"RUNNING".equals(inst.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程实例不存在或已结束");
        }
        WfNode node = nodeMapper.selectById(task.getNodeId());
        if (node == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程节点不存在");

        // 发起人与审批人隔离（经办确认节点由生成人本人确认，不适用）
        if (!"REPORT_GENERATION_TODO".equals(task.getNodeCode())
                && StringUtils.hasText(inst.getInitiatorId())
                && Objects.equals(inst.getInitiatorId(), user.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "发起人不能审批自己发起的流程");
        }

        // 数据报送流程的审批节点：校验表级 APPROVE 权限（经办节点由生成人确认，不作此校验）；委托任务按原授权人复核
        if ("REPORT_GENERATION".equals(inst.getBizType())
                && !"REPORT_GENERATION_TODO".equals(task.getNodeCode())
                && !user.isSuperAdmin()) {
            String modelId = extractModelId(inst.getBizId());
            String permUserId = StringUtils.hasText(task.getDelegateFrom())
                    ? task.getDelegateFrom() : user.getUserId();
            if (!modelPermissionService.has(permUserId, modelId, ModelPermissionChecker.ACTION_APPROVE)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "您没有该报表的审批权限，无法处理此任务");
            }
        }

        // 驳回一律回退上一节点；首节点无上一节点时前置拦截，避免产生半写入脏数据
        WfNode rejectTarget = null;
        if ("REJECT".equals(request.getResult())) {
            String action = node.getRejectAction();
            rejectTarget = findTargetNode(node, "SPECIFIED".equals(action) ? "SPECIFIED" : "BACK_TO_PREVIOUS");
            if (rejectTarget == null) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR, "当前已是第一节点，无法驳回");
            }
        }

        String newStatus = "APPROVE".equals(request.getResult()) ? "APPROVED" : "REJECTED";
        LocalDateTime now = LocalDateTime.now();
        // CAS：仅当任务仍为 PENDING 时更新，避免并发/双击重复审批
        UpdateWrapper<WfTask> taskUpdate = new UpdateWrapper<WfTask>()
                .eq("ID", task.getId()).eq("STATUS", "PENDING")
                .set("STATUS", newStatus)
                .set("OPINION", request.getOpinion())
                .set("APPROVE_TIME", now);
        int updated = baseMapper.update(null, taskUpdate);
        if (updated == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该任务已处理，请刷新后重试");
        }
        task.setStatus(newStatus);
        task.setOpinion(request.getOpinion());
        task.setApproveTime(now);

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

        instanceService.writeHistory(inst.getId(), node.getNodeCode(), null,
                "APPROVE".equals(request.getResult()) ? "APPROVE" : "REJECT",
                node.getId(), node.getNodeCode(), user.getUserId(), user.getRealName(), request.getOpinion());

        if ("REJECT".equals(request.getResult())) {
            skipPendingTasks(task.getInstanceId(), task.getNodeId());
            // 回退前清理目标节点及下游的历史任务（保留本次驳回任务作为已办记录），避免新一轮会签计数被历史任务污染
            int targetSort = rejectTarget.getSortNo() == null ? 0 : rejectTarget.getSortNo();
            remove(new QueryWrapper<WfTask>()
                    .eq("INSTANCE_ID", task.getInstanceId())
                    .ge("SORT_NO", targetSort)
                    .ne("ID", task.getId()));
            instanceService.createTasks(inst, rejectTarget);
            instanceService.writeHistory(inst.getId(), node.getNodeCode(), rejectTarget.getNodeCode(),
                    "RETURN", rejectTarget.getId(), rejectTarget.getNodeCode(),
                    user.getUserId(), user.getRealName(), "驳回至：" + rejectTarget.getNodeName());
            pushRejectMessages(inst, rejectTarget, user, request.getOpinion());
            return;
        }

        // 通过判定：ANY 任一通过 / ALL 全部通过 / RATIO 达到比例
        // 仅统计当前轮次有效任务（APPROVED + PENDING），排除历史 SKIPPED/REJECTED 行
        List<WfTask> nodeTasks = list(new QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", task.getInstanceId()).eq("NODE_ID", task.getNodeId())
                .in("STATUS", Arrays.asList("APPROVED", "PENDING")));
        int approved = 0;
        for (WfTask t : nodeTasks) if ("APPROVED".equals(t.getStatus())) approved++;
        int total = nodeTasks.size();
        String mode = StringUtils.hasText(node.getApproveMode()) ? node.getApproveMode() : "ANY";
        int ratio = node.getApproveRatio() == null ? 100 : node.getApproveRatio();
        boolean done;
        if ("ALL".equals(mode)) done = total > 0 && approved >= total;
        else if ("RATIO".equals(mode)) done = total > 0 && approved * 100 >= total * ratio;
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
                if (r == null) {
                    failures.add("审批请求不能为空");
                    continue;
                }
                try {
                    // 经由 Spring 代理调用，逐条独立事务；单条失败仅回滚该条并记录原因
                    self.approve(r);
                    success++;
                } catch (Exception e) {
                    log.warn("批量审批单条失败 taskId={}: {}", r.getTaskId(), e.getMessage());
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
    @Transactional(rollbackFor = Exception.class)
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
        WfInstance inst = StringUtils.hasText(instanceId) ? instanceMapper.selectById(instanceId) : null;
        if (inst != null && "RUNNING".equals(inst.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "流程仍在运行中，无法删除已办事项，请等待流程结束后再清理");
        }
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
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(String taskId) {
        LoginUser user = currentUser();
        WfTask task = getById(taskId);
        if (task == null) throw new BusinessException(ResultCode.PARAM_ERROR, "任务不存在或已删除");
        if (!"APPROVED".equals(task.getStatus())) throw new BusinessException(ResultCode.PARAM_ERROR, "仅已通过的任务可撤回");
        if (!user.isSuperAdmin() && !Objects.equals(task.getAssigneeId(), user.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权撤回此任务");
        }
        WfInstance inst = instanceMapper.selectById(task.getInstanceId());
        if (inst == null || !"RUNNING".equals(inst.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程已结束，无法撤回");
        }
        int mySort = task.getSortNo() == null ? 0 : task.getSortNo();
        // 后续节点若已有人处理，则不许撤回
        for (WfTask t : list(new QueryWrapper<WfTask>().eq("INSTANCE_ID", task.getInstanceId()))) {
            int sort = t.getSortNo() == null ? 0 : t.getSortNo();
            if (sort > mySort && ("APPROVED".equals(t.getStatus()) || "REJECTED".equals(t.getStatus()))) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "下一节点已处理，无法撤回");
            }
        }
        // 删除后续节点（尚未处理）的任务
        for (WfTask t : list(new QueryWrapper<WfTask>().eq("INSTANCE_ID", task.getInstanceId()))) {
            int sort = t.getSortNo() == null ? 0 : t.getSortNo();
            if (sort > mySort && "PENDING".equals(t.getStatus())) removeById(t.getId());
        }
        // 我方意见清除
        opinionMapper.delete(new QueryWrapper<WfOpinion>()
                .eq("TASK_ID", task.getId()).eq("APPROVER_ID", user.getUserId()));
        // 我的任务回到待办（CAS：仍为 APPROVED 才更新）
        int taskRows = baseMapper.update(null, new UpdateWrapper<WfTask>()
                .eq("ID", task.getId()).eq("STATUS", "APPROVED")
                .set("STATUS", "PENDING").set("OPINION", null).set("APPROVE_TIME", null));
        if (taskRows == 0) throw new BusinessException(ResultCode.BUSINESS_ERROR, "任务状态已变更，无法撤回");
        task.setStatus("PENDING");
        task.setOpinion(null);
        task.setApproveTime(null);
        // 实例当前节点回退（CAS：仍为 RUNNING 才更新）
        int instRows = instanceMapper.update(null, new UpdateWrapper<WfInstance>()
                .eq("ID", inst.getId()).eq("STATUS", "RUNNING")
                .set("CURRENT_NODE_ID", task.getNodeId()).set("CURRENT_NODE_CODE", task.getNodeCode()));
        if (instRows == 0) throw new BusinessException(ResultCode.BUSINESS_ERROR, "流程已结束，无法撤回");
        inst.setCurrentNodeId(task.getNodeId());
        inst.setCurrentNodeCode(task.getNodeCode());
        instanceService.writeHistory(inst.getId(), task.getNodeCode(), task.getNodeCode(),
                "WITHDRAW", task.getNodeId(), task.getNodeCode(),
                user.getUserId(), user.getRealName(), "撤回至待办");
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
        LocalDateTime endTime = LocalDateTime.now();
        int rows = instanceMapper.update(null, new UpdateWrapper<WfInstance>()
                .eq("ID", inst.getId()).eq("STATUS", "RUNNING")
                .set("STATUS", result).set("END_TIME", endTime));
        if (rows == 0) throw new BusinessException(ResultCode.BUSINESS_ERROR, "流程实例已结束，操作失败");
        inst.setStatus(result);
        inst.setEndTime(endTime);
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

    /** 驳回回退后，给上一节点的新处理人下发站内通知；通知失败不影响审批主流程 */
    private void pushRejectMessages(WfInstance inst, WfNode target, LoginUser operator, String opinion) {
        try {
            List<WfTask> returned = list(new QueryWrapper<WfTask>()
                    .eq("INSTANCE_ID", inst.getId())
                    .eq("NODE_ID", target.getId())
                    .eq("STATUS", "PENDING"));
            Map<String, String> receivers = new LinkedHashMap<>();
            for (WfTask t : returned) {
                if (StringUtils.hasText(t.getAssigneeId())) {
                    receivers.putIfAbsent(t.getAssigneeId(), t.getAssigneeName());
                }
            }
            if (receivers.isEmpty()) return;

            String modelId = extractModelId(inst.getBizId());
            String period = extractPeriod(inst.getBizId());
            MetaLookupApi.ModelBrief model = StringUtils.hasText(modelId) ? metaLookupApi.model(modelId) : null;
            String modelName = model != null && StringUtils.hasText(model.getModelName())
                    ? model.getModelName() : inst.getTitle();
            if (!StringUtils.hasText(modelName)) modelName = "报送事项";
            String moduleId = model == null ? null : model.getModuleId();
            String moduleName = null;
            if (StringUtils.hasText(moduleId)) {
                MetaLookupApi.ModuleBrief module = metaLookupApi.module(moduleId);
                if (module != null) moduleName = module.getModuleName();
            }
            String linkUrl = "/workflow/task?tab=todo"
                    + (StringUtils.hasText(moduleId) ? "&moduleId=" + moduleId : "");
            String operatorName = StringUtils.hasText(operator.getRealName())
                    ? operator.getRealName() : operator.getUsername();
            String title = "审批退回：" + modelName;
            String content = "期次 " + (StringUtils.hasText(period) ? period : "-")
                    + " 的报送事项被 " + operatorName + " 驳回至「"
                    + (StringUtils.hasText(target.getNodeName()) ? target.getNodeName() : "上一节点")
                    + "」，请及时处理。审批意见："
                    + (StringUtils.hasText(opinion) ? opinion : "无");

            String sql = "INSERT INTO SYS_MESSAGE (ID, RECEIVER_ID, RECEIVER_NAME, MSG_TYPE, CATEGORY, "
                    + "TITLE, CONTENT, BIZ_ID, MODULE_ID, MODULE_NAME, LINK_URL, READ_FLAG, CREATE_BY, CREATE_TIME, DELETED) "
                    + "VALUES (SYS_GUID(), ?, ?, 'SITE', 'APPROVE', ?, ?, ?, ?, ?, ?, 0, ?, CURRENT_TIMESTAMP, 0)";
            for (Map.Entry<String, String> receiver : receivers.entrySet()) {
                jdbcTemplate.update(sql,
                        receiver.getKey(), abbreviate(receiver.getValue(), 64),
                        abbreviate(title, 200), abbreviate(content, 1000),
                        abbreviate(inst.getBizId(), 128), moduleId,
                        abbreviate(moduleName, 64), abbreviate(linkUrl, 300),
                        operator.getUserId());
            }
        } catch (Exception e) {
            log.warn("驳回通知推送失败, instanceId={}", inst == null ? null : inst.getId(), e);
        }
    }

    private String abbreviate(String text, int max) {
        if (text == null) return null;
        return text.length() <= max ? text : text.substring(0, max);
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
