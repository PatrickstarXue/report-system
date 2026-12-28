package com.bank.report.system.workflow.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.workflow.dto.ApprovalRequest;
import com.bank.report.system.workflow.dto.DelegateSaveRequest;
import com.bank.report.system.workflow.dto.TaskQuery;
import com.bank.report.system.workflow.dto.WorkflowTaskVO;
import com.bank.report.system.workflow.entity.WfDelegate;
import com.bank.report.system.workflow.entity.WfTask;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Map;

public interface WfTaskService extends IService<WfTask> {

    /** 当前登录人的待办/已办（含报表名称、机构、期数） */
    PageResult<WorkflowTaskVO> page(TaskQuery query);

    /** 当前登录人待办计数：total 总数 / operate 数据经办 / review 数据审核 */
    Map<String, Integer> counts(String moduleId);

    void approve(ApprovalRequest request);

    /** 批量审批：逐条执行，返回成功/失败统计 */
    Map<String, Object> batchApprove(List<ApprovalRequest> requests);

    /** 删除数据报送待办（同时删除该表该期全部待办），返回删除数量 */
    int deleteTodo(String taskId);

    /**
     * 删除已办事项：流程实例已结束时清理该实例的全部任务、意见、历史与实例，
     * 删除后同一报表同一期次可重新生成报送事项；流程仍在运行时拒绝删除。
     */
    int deleteDone(String taskId);

    /** 撤回已通过任务：下一节点未处理时退回我的待办 */
    void withdraw(String taskId);

    void delegate(DelegateSaveRequest request);

    List<WfDelegate> delegateList();

    void cancelDelegate(String id);

    /** 审批意见模板（内置常用语） */
    List<String> opinionTemplates();
}
