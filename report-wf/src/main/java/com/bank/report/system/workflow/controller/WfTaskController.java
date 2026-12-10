package com.bank.report.system.workflow.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.workflow.dto.ApprovalRequest;
import com.bank.report.system.workflow.dto.DelegateSaveRequest;
import com.bank.report.system.workflow.dto.TaskQuery;
import com.bank.report.system.workflow.dto.WorkflowTaskVO;
import com.bank.report.system.workflow.entity.WfDelegate;
import com.bank.report.system.workflow.entity.WfTask;
import com.bank.report.system.workflow.service.WfTaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/workflow/task")
public class WfTaskController {

    @Autowired private WfTaskService taskService;

    @GetMapping("/page")
    @RequirePermission("workflow:task:list")
    public Result<PageResult<WorkflowTaskVO>> page(@ModelAttribute TaskQuery query) {
        return Result.ok(taskService.page(query));
    }

    @GetMapping("/counts")
    @RequirePermission("workflow:task:list")
    public Result<java.util.Map<String, Integer>> counts(@RequestParam(value = "moduleId", required = false) String moduleId) {
        return Result.ok(taskService.counts(moduleId));
    }

    @PostMapping("/delete-todo")
    @RequirePermission("workflow:task:edit")
    @AuditLog(module = "审批流", operation = "删除数据报送待办", type = "DELETE")
    public Result<Integer> deleteTodo(@RequestParam("taskId") String taskId) {
        return Result.ok(taskService.deleteTodo(taskId));
    }

    @PostMapping("/delete-done")
    @RequirePermission("workflow:task:edit")
    @AuditLog(module = "审批流", operation = "删除已办事项", type = "DELETE")
    public Result<Integer> deleteDone(@RequestParam("taskId") String taskId) {
        return Result.ok(taskService.deleteDone(taskId));
    }

    @PostMapping("/withdraw")
    @RequirePermission("workflow:task:edit")
    @AuditLog(module = "审批流", operation = "撤回已办任务", type = "UPDATE")
    public Result<Void> withdraw(@RequestParam("taskId") String taskId) {
        taskService.withdraw(taskId);
        return Result.ok();
    }

    @GetMapping("/opinion-templates")
    @RequirePermission("workflow:task:list")
    public Result<List<String>> opinionTemplates() {
        return Result.ok(taskService.opinionTemplates());
    }

    @PostMapping("/approve")
    @RequirePermission("workflow:task:approve")
    @AuditLog(module = "审批流", operation = "审批任务", type = "UPDATE")
    public Result<Void> approve(@RequestBody @Valid ApprovalRequest request) {
        taskService.approve(request);
        return Result.ok();
    }

    @PostMapping("/batch-approve")
    @RequirePermission("workflow:task:approve")
    @AuditLog(module = "审批流", operation = "批量审批", type = "UPDATE")
    public Result<java.util.Map<String, Object>> batchApprove(@RequestBody List<ApprovalRequest> requests) {
        return Result.ok(taskService.batchApprove(requests));
    }

    @GetMapping("/delegate/list")
    @RequirePermission("workflow:task:list")
    public Result<List<WfDelegate>> delegateList() {
        return Result.ok(taskService.delegateList());
    }

    @PostMapping("/delegate")
    @RequirePermission("workflow:task:edit")
    @AuditLog(module = "审批流", operation = "设置委托代办", type = "INSERT")
    public Result<Void> delegate(@RequestBody @Valid DelegateSaveRequest request) {
        taskService.delegate(request);
        return Result.ok();
    }

    @DeleteMapping("/delegate/{id}")
    @RequirePermission("workflow:task:edit")
    @AuditLog(module = "审批流", operation = "取消委托代办", type = "DELETE")
    public Result<Void> cancelDelegate(@PathVariable("id") String id) {
        taskService.cancelDelegate(id);
        return Result.ok();
    }
}
