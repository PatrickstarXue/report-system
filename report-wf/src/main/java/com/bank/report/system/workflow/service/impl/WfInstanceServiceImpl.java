package com.bank.report.system.workflow.service.impl;

import com.bank.report.common.api.auth.SysLookupApi;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.workflow.dto.InstanceQuery;
import com.bank.report.system.workflow.dto.ProcessDetailVO;
import com.bank.report.system.workflow.entity.*;
import com.bank.report.system.workflow.mapper.*;
import com.bank.report.system.workflow.service.WfDefinitionService;
import com.bank.report.system.workflow.service.WfInstanceService;
import com.bank.report.common.api.auth.ModelPermissionChecker;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class WfInstanceServiceImpl extends ServiceImpl<WfInstanceMapper, WfInstance> implements WfInstanceService {

    @Autowired private WfDefinitionService definitionService;
    @Autowired private WfNodeMapper nodeMapper;
    @Autowired private WfTaskMapper taskMapper;
    @Autowired private WfHistoryMapper historyMapper;
    @Autowired private WfOpinionMapper opinionMapper;
    @Autowired private WfDelegateMapper delegateMapper;
    @Autowired private SysLookupApi sysLookupApi;
    @Autowired private ModelPermissionChecker modelPermissionService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String start(String defCode, String bizId, String bizType, String title,
                        String operatorId, String operatorName) {
        return startWithVersion(defCode, null, bizId, bizType, title, operatorId, operatorName);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String startWithVersion(String defCode, String versionId, String bizId, String bizType, String title,
                                   String operatorId, String operatorName) {
        if (!StringUtils.hasText(bizId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "业务标识不能为空");
        }
        WfDefinition def = definitionService.getByCode(defCode);
        if (def == null || !"ENABLED".equals(def.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程定义不存在或已停用：" + defCode);
        }
        // 以流程定义行锁串行化同一流程的并发发起，避免产生重复在途实例
        jdbcTemplate.queryForList("SELECT ID FROM SYS_WF_DEFINITION WHERE ID = ? FOR UPDATE", def.getId());
        String instanceBizType = StringUtils.hasText(bizType) ? bizType : "REPORT_BATCH";
        Long running = count(new QueryWrapper<WfInstance>()
                .eq("BIZ_ID", bizId).eq("BIZ_TYPE", instanceBizType).eq("STATUS", "RUNNING"));
        if (running != null && running > 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "该事项已存在运行中的流程实例，请勿重复发起");
        }
        String useVersion = StringUtils.hasText(versionId) ? versionId : def.getCurrentVersion();
        List<WfNode> nodes = nodeMapper.selectList(new QueryWrapper<WfNode>()
                .eq("VERSION_ID", useVersion).orderByAsc("SORT_NO"));
        if (nodes.isEmpty()) throw new BusinessException(ResultCode.PARAM_ERROR, "流程未配置审批节点");

        WfInstance inst = new WfInstance();
        inst.setDefId(def.getId());
        inst.setVersionId(useVersion);
        inst.setBizId(bizId);
        inst.setBizType(instanceBizType);
        inst.setTitle(StringUtils.hasText(title) ? title : def.getDefName());
        inst.setInitiatorId(operatorId);
        inst.setInitiatorName(operatorName);
        inst.setStatus("RUNNING");
        inst.setStartTime(LocalDateTime.now());
        save(inst);

        writeHistory(inst.getId(), null, null, "START", null, nodes.get(0).getNodeCode(),
                operatorId, operatorName, "流程发起");
        createTasks(inst, nodes.get(0));
        return inst.getId();
    }

    /** 为指定节点解析候选处理人，供建任务与流程图展示共用。
     *  数据报送流程严格按表级授权派发：经办节点=FILL 权限用户，审批节点=APPROVE 权限用户；超管拥有全部权限一并纳入。 */
    private List<Assignee> assigneesFor(WfInstance inst, WfNode node) {
        List<Assignee> assignees = resolveAssignees(inst, node);
        if ("REPORT_GENERATION".equals(inst.getBizType())) {
            String modelId = extractModelId(inst.getBizId());
            if (StringUtils.hasText(modelId)) {
                boolean operateNode = "REPORT_GENERATION_TODO".equals(node.getNodeCode());
                Set<String> userIds = new LinkedHashSet<>(operateNode
                        ? modelPermissionService.fillerUserIds(modelId)
                        : modelPermissionService.approverUserIds(modelId));
                // 超管对任何模型拥有全部表级权限，应与授权用户一起收到待办
                userIds.addAll(sysLookupApi.userIdSetOfRoles(Collections.singletonList("SUPER_ADMIN")));
                if (!userIds.isEmpty()) {
                    List<Assignee> byPerm = new ArrayList<>();
                    Map<String, SysLookupApi.UserBrief> users = sysLookupApi.users(new ArrayList<>(userIds));
                    for (String uid : userIds) {
                        SysLookupApi.UserBrief u = users.get(uid);
                        byPerm.add(new Assignee(uid, u == null ? uid : u.getRealName()));
                    }
                    assignees = byPerm;
                } else {
                    assignees = superAdminAssignees();
                }
            }
        }
        if (assignees.isEmpty()) {
            String nodeLabel = StringUtils.hasText(node.getNodeName()) ? node.getNodeName()
                    : (StringUtils.hasText(node.getNodeCode()) ? node.getNodeCode() : "未知节点");
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "节点「" + nodeLabel + "」未配置有效审批人，无法发起流程");
        }
        return assignees;
    }

    /** 为指定节点创建任务（含委托改派） */
    public void createTasks(WfInstance inst, WfNode node) {
        if (inst == null || !StringUtils.hasText(inst.getId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程实例不存在，无法创建任务");
        }
        if (node == null || !StringUtils.hasText(node.getId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "流程节点不存在，无法创建任务");
        }
        List<Assignee> assignees = assigneesFor(inst, node);
        for (Assignee a : assignees) {
            if (a == null || !StringUtils.hasText(a.id)) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "节点「" + node.getNodeName() + "」存在无效审批人，无法创建任务");
            }
            WfTask task = new WfTask();
            task.setInstanceId(inst.getId());
            task.setNodeId(node.getId());
            task.setNodeCode(node.getNodeCode());
            task.setNodeName(node.getNodeName());
            task.setAssigneeId(a.id);
            task.setAssigneeName(a.name);
            task.setStatus("PENDING");
            task.setSortNo(node.getSortNo() == null ? 0 : node.getSortNo());
            if (node.getTimeoutHours() != null && node.getTimeoutHours() > 0) {
                task.setDueTime(LocalDateTime.now().plusHours(node.getTimeoutHours()));
            }
            WfDelegate delegate = findDelegate(a.id);
            if (delegate != null) {
                task.setDelegateFrom(a.id);
                task.setAssigneeId(delegate.getToUserId());
                task.setAssigneeName(delegate.getToUserName());
            }
            taskMapper.insert(task);
        }
        int rows = baseMapper.update(null, new UpdateWrapper<WfInstance>()
                .eq("ID", inst.getId()).eq("STATUS", "RUNNING")
                .set("CURRENT_NODE_ID", node.getId()).set("CURRENT_NODE_CODE", node.getNodeCode()));
        if (rows == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "流程实例已结束，无法流转");
        }
        inst.setCurrentNodeId(node.getId());
        inst.setCurrentNodeCode(node.getNodeCode());
    }

    private List<Assignee> resolveAssignees(WfInstance inst, WfNode node) {
        String type = node.getAssignType() == null ? "ROLE" : node.getAssignType();
        String value = node.getAssignValue();
        if ("INITIATOR".equals(type)) {
            return Collections.singletonList(new Assignee(inst.getInitiatorId(), inst.getInitiatorName()));
        }
        if (!StringUtils.hasText(value)) return Collections.emptyList();
        List<String> values = Arrays.stream(value.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
        if ("USER".equals(type)) {
            List<Assignee> result = new ArrayList<>();
            Map<String, SysLookupApi.UserBrief> briefs = sysLookupApi.users(values);
            for (String id : values) {
                SysLookupApi.UserBrief u = briefs.get(id);
                result.add(new Assignee(id, u == null ? id : u.getRealName()));
            }
            return result;
        }
        // ROLE：角色编码 -> 用户ID，用户信息统一由系统服务提供
        List<String> userIds = new ArrayList<>(sysLookupApi.userIdSetOfRoles(values));
        if (userIds.isEmpty()) return Collections.emptyList();
        List<Assignee> result = new ArrayList<>();
        for (SysLookupApi.UserBrief u : sysLookupApi.users(userIds).values()) {
            result.add(new Assignee(u.getUserId(), u.getRealName()));
        }
        return result;
    }

    /** 数据报送实例 BIZ_ID = modelId|period */
    private String extractModelId(String bizId) {
        if (!StringUtils.hasText(bizId)) return null;
        int idx = bizId.indexOf('|');
        return idx > 0 ? bizId.substring(0, idx) : null;
    }

    /** 全部启用的超级管理员用户（审批人交集为空时的兜底） */
    private List<Assignee> superAdminAssignees() {
        List<Assignee> result = new ArrayList<>();
        List<String> userIds = new ArrayList<>(sysLookupApi.userIdSetOfRoles(
                Collections.singletonList("SUPER_ADMIN")));
        if (userIds.isEmpty()) return result;
        for (SysLookupApi.UserBrief u : sysLookupApi.users(userIds).values()) {
            result.add(new Assignee(u.getUserId(), u.getRealName()));
        }
        return result;
    }

    private WfDelegate findDelegate(String userId) {
        LocalDateTime now = LocalDateTime.now();
        return delegateMapper.selectOne(new QueryWrapper<WfDelegate>()
                .eq("FROM_USER_ID", userId).eq("STATUS", "ENABLED")
                .and(w -> w.isNull("START_TIME").or().le("START_TIME", now))
                .and(w -> w.isNull("END_TIME").or().ge("END_TIME", now))
                .last("LIMIT 1"));
    }

    @Override
    public ProcessDetailVO detail(String instanceId) {
        WfInstance inst = getById(instanceId);
        if (inst == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程实例不存在");
        ProcessDetailVO vo = new ProcessDetailVO();
        vo.setInstance(inst);
        if (StringUtils.hasText(inst.getVersionId())) {
            List<WfNode> nodes = nodeMapper.selectList(new QueryWrapper<WfNode>()
                    .eq("VERSION_ID", inst.getVersionId()).orderByAsc("SORT_NO"));
            vo.setNodes(nodes);
            Map<String, List<String>> nodeUsers = new LinkedHashMap<>();
            for (WfNode node : nodes) {
                List<String> names = new ArrayList<>();
                try {
                    for (Assignee a : assigneesFor(inst, node)) {
                        if (StringUtils.hasText(a.name) && !names.contains(a.name)) names.add(a.name);
                    }
                } catch (Exception ignore) {
                    // 节点未配置有效审批人时仅展示空名单，不影响实例详情查看
                }
                nodeUsers.put(node.getNodeCode(), names);
            }
            vo.setNodeUsers(nodeUsers);
        }
        vo.setTasks(taskMapper.selectList(new QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", instanceId).orderByAsc("SORT_NO").orderByAsc("CREATE_TIME")));
        vo.setOpinions(opinionMapper.selectList(new QueryWrapper<WfOpinion>()
                .eq("INSTANCE_ID", instanceId).orderByAsc("CREATE_TIME")));
        vo.setHistory(historyMapper.selectList(new QueryWrapper<WfHistory>()
                .eq("INSTANCE_ID", instanceId).orderByAsc("CREATE_TIME")));
        return vo;
    }

    @Override
    public PageResult<WfInstance> page(InstanceQuery query) {
        QueryWrapper<WfInstance> w = new QueryWrapper<>();
        if (StringUtils.hasText(query.getBizId())) w.eq("BIZ_ID", query.getBizId());
        if (StringUtils.hasText(query.getBizType())) w.eq("BIZ_TYPE", query.getBizType());
        if (StringUtils.hasText(query.getStatus())) w.eq("STATUS", query.getStatus());
        if (Boolean.TRUE.equals(query.getMine())) {
            w.eq("INITIATOR_ID", UserContext.get() == null ? "-" : UserContext.get().getUserId());
        }
        w.orderByDesc("CREATE_TIME");
        IPage<WfInstance> p = page(new Page<>(query.getPageNum(), query.getPageSize()), w);
        return PageResult.of(p);
    }

    @Override
    public WfInstance currentByBiz(String bizId) {
        return getOne(new QueryWrapper<WfInstance>().eq("BIZ_ID", bizId)
                .orderByDesc("CREATE_TIME").last("LIMIT 1"), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(String instanceId, String reason) {
        WfInstance inst = getById(instanceId);
        if (inst == null) throw new BusinessException(ResultCode.PARAM_ERROR, "流程实例不存在");
        if (!"RUNNING".equals(inst.getStatus())) throw new BusinessException(ResultCode.PARAM_ERROR, "流程已结束");
        LocalDateTime endTime = LocalDateTime.now();
        int rows = baseMapper.update(null, new UpdateWrapper<WfInstance>()
                .eq("ID", instanceId).eq("STATUS", "RUNNING")
                .set("STATUS", "CANCELLED").set("END_TIME", endTime));
        if (rows == 0) throw new BusinessException(ResultCode.BUSINESS_ERROR, "流程已结束或状态已变更");
        inst.setStatus("CANCELLED");
        inst.setEndTime(endTime);
        List<WfTask> pending = taskMapper.selectList(new QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", instanceId).eq("STATUS", "PENDING"));
        for (WfTask t : pending) {
            t.setStatus("SKIPPED");
            taskMapper.updateById(t);
        }
        writeHistory(instanceId, inst.getCurrentNodeCode(), null, "CANCEL", null, null,
                UserContext.get() == null ? null : UserContext.get().getUserId(),
                UserContext.get() == null ? null : UserContext.get().getRealName(), reason);
    }

    public void writeHistory(String instanceId, String fromNode, String toNode, String action,
                             String nodeId, String nodeCode, String operatorId, String operatorName, String opinion) {
        WfHistory h = new WfHistory();
        h.setInstanceId(instanceId);
        h.setNodeId(nodeId);
        h.setNodeCode(nodeCode);
        h.setAction(action);
        h.setFromNode(fromNode);
        h.setToNode(toNode);
        h.setOperatorId(operatorId);
        h.setOperatorName(operatorName);
        h.setOpinion(opinion);
        h.setCreateTime(LocalDateTime.now());
        historyMapper.insert(h);
    }

    private static class Assignee {
        final String id;
        final String name;
        Assignee(String id, String name) { this.id = id; this.name = name; }
    }
}
