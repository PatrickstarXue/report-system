package com.bank.report.system.workflow.service;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.workflow.entity.WfDefinition;
import com.bank.report.system.workflow.entity.WfInstance;
import com.bank.report.system.workflow.entity.WfNode;
import com.bank.report.system.workflow.entity.WfTask;
import com.bank.report.system.workflow.mapper.WfInstanceMapper;
import com.bank.report.system.workflow.mapper.WfNodeMapper;
import com.bank.report.system.workflow.mapper.WfTaskMapper;
import com.bank.report.system.workflow.service.impl.WfInstanceServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 数据报送待办：报表生成成功后按需创建，派发给当前生成人及所有对该模块有权限的人员。
 * 不参与报送批次审批流，业务类型固定 REPORT_GENERATION（内部兼容编码）。
 */
@Service
public class ReportGenerationTodoService {

    public static final String BIZ_TYPE = "REPORT_GENERATION";
    public static final String NODE_CODE = "REPORT_GENERATION_TODO";
    /** 唯一流程定义编码（待办节点兼容旧编码用于前端识别） */
    private static final String DEF_CODE = "WF_DATA_REPORT";

    @Autowired private WfDefinitionService definitionService;
    @Autowired private WfInstanceMapper instanceMapper;
    @Autowired private WfNodeMapper nodeMapper;
    @Autowired private WfTaskMapper taskMapper;
    @Autowired private WfInstanceServiceImpl instanceService;
    @Autowired private ModuleWfConfigService moduleWfConfigService;
    @Autowired private com.bank.report.system.message.service.MessageService messageService;
    @Autowired private SysReportGenerationMapper generationMapper;

    /** 同“表 + 期”是否已存在报送事项（不区分节点/状态，唯一性约束） */
    public boolean existsAny(String modelId, String period) {
        if (!StringUtils.hasText(modelId) || !StringUtils.hasText(period)) return false;
        Long count = instanceMapper.selectCount(new QueryWrapper<WfInstance>()
                .eq("BIZ_TYPE", BIZ_TYPE).eq("BIZ_ID", bizId(modelId, period)));
        return count != null && count > 0;
    }

    /** 同“表 + 期”是否已有未处理待办 */
    public boolean existsPending(String modelId, String period) {
        if (!StringUtils.hasText(modelId) || !StringUtils.hasText(period)) return false;
        List<WfInstance> instances = instanceMapper.selectList(new QueryWrapper<WfInstance>()
                .eq("BIZ_TYPE", BIZ_TYPE).eq("BIZ_ID", bizId(modelId, period)));
        if (instances == null || instances.isEmpty()) return false;
        List<String> ids = new ArrayList<>();
        for (WfInstance i : instances) ids.add(i.getId());
        Long count = taskMapper.selectCount(new QueryWrapper<WfTask>()
                .in("INSTANCE_ID", ids).eq("STATUS", "PENDING"));
        return count != null && count > 0;
    }

    /** 同“表 + 期”是否已有已处理任务（已办） */
    public boolean existsHandled(String modelId, String period) {
        if (!StringUtils.hasText(modelId) || !StringUtils.hasText(period)) return false;
        List<WfInstance> instances = instanceMapper.selectList(new QueryWrapper<WfInstance>()
                .eq("BIZ_TYPE", BIZ_TYPE).eq("BIZ_ID", bizId(modelId, period)));
        if (instances == null || instances.isEmpty()) return false;
        List<String> ids = new ArrayList<>();
        for (WfInstance i : instances) ids.add(i.getId());
        Long count = taskMapper.selectCount(new QueryWrapper<WfTask>()
                .in("INSTANCE_ID", ids).in("STATUS", "APPROVED", "REJECTED"));
        return count != null && count > 0;
    }

    /** 删除同“表 + 期”的全部任务及实例（重报前置），仅超管可调用 */
    public int deleteHandled(String modelId, String period, LoginUser user) {
        if (user == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "请先登录");
        }
        // 重报申请：持 PROCESS_REAPPLY 功能权限的用户可删除当期流程再重建；
        // 入口已由 ReapplyController 的权限注解拦截，这里不再限超管
        List<WfInstance> instances = instanceMapper.selectList(new QueryWrapper<WfInstance>()
                .eq("BIZ_TYPE", BIZ_TYPE).eq("BIZ_ID", bizId(modelId, period)));
        if (instances == null || instances.isEmpty()) return 0;
        int count = 0;
        for (WfInstance inst : instances) {
            List<WfTask> tasks = taskMapper.selectList(new QueryWrapper<WfTask>()
                    .eq("INSTANCE_ID", inst.getId()));
            for (WfTask t : tasks) {
                taskMapper.deleteById(t.getId());
                count++;
            }
            instanceService.writeHistory(inst.getId(), inst.getCurrentNodeCode(), null, "CANCEL",
                    null, null, user.getUserId(), user.getRealName(), "重报申请删除已办任务");
            instanceMapper.deleteById(inst.getId());
        }
        return count;
    }

    /**
     * 发起数据报送流程：首节点经办（当前生成人无需选人），随后按模块自定义审批节点流转。
     * 仍复用原业务类型 REPORT_GENERATION 与 BIZ_ID=modelId|period，保证待办拦截/删除逻辑兼容。
     *
     * @return 首节点派发人数（通常为 1：当前生成人）
     */
    public int create(String moduleId, String moduleCode, String modelId, String modelName, String period,
                      String operatorId, String operatorName) {
        // 唯一性约束：同一报表 + 期次（同一机构维度）在经办/审核/已办任一环节都只允许存在一条事项
        if (existsAny(modelId, period)) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "「" + modelName + "」" + period + " 已存在数据报送事项（经办/审核/已办均算），"
                            + "请先删除已办事项后再重新生成");
        }
        WfDefinition def = definitionService.getByCode(DEF_CODE);
        if (def == null || !"ENABLED".equals(def.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "数据报送流程未初始化，请先执行 sql/14_data_report_flow_init_dm8.sql");
        }
        String versionId = moduleWfConfigService.ensureVersion(moduleId);
        String instanceId = instanceService.startWithVersion(DEF_CODE, versionId, bizId(modelId, period),
                BIZ_TYPE, modelName + " " + period + " 数据报送待办", operatorId, operatorName);

        List<WfTask> tasks = taskMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", instanceId).eq("STATUS", "PENDING"));
        List<SysReportGeneration> gens = generationMapper.selectList(new QueryWrapper<SysReportGeneration>()
                .eq("MODEL_ID", modelId).eq("PERIOD", period).eq("DELETED", 0));
        for (SysReportGeneration g : gens) {
            g.setTodoRound((g.getTodoRound() == null ? 0 : g.getTodoRound()) + 1);
            generationMapper.updateById(g);
        }
        // 待办到达站内消息：推给首节点处理人（生成人）
        try {
            messageService.push(operatorId, operatorName, "TODO_ARRIVE",
                    "待办到达：" + modelName,
                    "期次 " + period + " 的数据报送待办已生成，请及时处理",
                    modelId + "|" + period, "/workflow/task?tab=todo&moduleId=" + moduleId,
                    moduleId, moduleCode);
        } catch (Exception me) { /* 消息推送失败不影响主流程 */ }
        return tasks == null ? 0 : tasks.size();
    }

    /** 删除当期该表全部待办（含其他被派发人），删除后允许重新生成 */
    public int delete(String taskId, LoginUser user) {
        WfTask task = taskMapper.selectById(taskId);
        if (task == null || !NODE_CODE.equals(task.getNodeCode()) || !"PENDING".equals(task.getStatus())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "待办任务不存在或已处理");
        }
        if (!user.isSuperAdmin() && !Objects.equals(task.getAssigneeId(), user.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权删除此待办任务");
        }
        List<WfTask> pending = taskMapper.selectList(new QueryWrapper<WfTask>()
                .eq("INSTANCE_ID", task.getInstanceId()).eq("STATUS", "PENDING"));
        for (WfTask t : pending) taskMapper.deleteById(t.getId());

        WfInstance inst = instanceMapper.selectById(task.getInstanceId());
        if (inst != null) {
            inst.setStatus("CANCELLED");
            inst.setEndTime(LocalDateTime.now());
            instanceMapper.updateById(inst);
            instanceService.writeHistory(inst.getId(), inst.getCurrentNodeCode(), null, "CANCEL",
                    null, null, user.getUserId(), user.getRealName(), "删除数据报送待办，允许重新生成");
            instanceMapper.deleteById(inst.getId());
        }
        return pending.size();
    }

    private String bizId(String modelId, String period) {
        return modelId + "|" + period;
    }
}
