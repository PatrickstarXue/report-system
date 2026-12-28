package com.bank.report.system.schedule.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.schedule.dto.MonitorQuery;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.bank.report.system.schedule.entity.SysJobPlanRun;
import com.bank.report.system.schedule.service.ScheduleMonitorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/schedule/monitor")
public class ScheduleMonitorController {

    @Autowired
    private ScheduleMonitorService monitorService;

    @GetMapping("/plan/page")
    @RequirePermission("menu:schedule:monitor")
    public Result<PageResult<SysJobPlanRun>> planRuns(MonitorQuery query) {
        return Result.ok(monitorService.planRuns(query));
    }

    @GetMapping("/plan/{runId}/executions")
    @RequirePermission("menu:schedule:monitor")
    public Result<List<SysJobExecution>> runExecutions(@PathVariable("runId") String runId) {
        return Result.ok(monitorService.runExecutions(runId));
    }

    @PostMapping("/plan/{runId}/rerun")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "重新运行计划", type = "OTHER")
    public Result<Void> rerunPlan(@PathVariable("runId") String runId) {
        monitorService.rerunPlan(runId);
        return Result.ok();
    }

    @PostMapping("/plan/batch-rerun")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "批量重运行计划", type = "OTHER")
    public Result<Void> batchRerunPlans(@RequestBody List<String> ids) {
        monitorService.batchRerunPlans(ids);
        return Result.ok();
    }

    @DeleteMapping("/plan/batch-delete")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "批量删除计划监控", type = "DELETE")
    public Result<Void> batchDeletePlanRuns(@RequestBody List<String> ids) {
        monitorService.batchDeletePlanRuns(ids);
        return Result.ok();
    }

    @DeleteMapping("/plan/{runId}")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "删除计划监控", type = "DELETE")
    public Result<Void> deletePlanRun(@PathVariable("runId") String runId) {
        monitorService.deletePlanRun(runId);
        return Result.ok();
    }

    @GetMapping("/job/page")
    @RequirePermission("menu:schedule:monitor")
    public Result<PageResult<SysJobExecution>> jobExecutions(MonitorQuery query) {
        return Result.ok(monitorService.jobExecutions(query));
    }

    @PostMapping("/job/{executionId}/rerun")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "重新运行作业", type = "OTHER")
    public Result<Void> rerunJob(@PathVariable("executionId") String executionId) {
        monitorService.rerunJob(executionId);
        return Result.ok();
    }

    @PostMapping("/job/batch-rerun")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "批量重运行作业", type = "OTHER")
    public Result<Void> batchRerunJobs(@RequestBody List<String> ids) {
        monitorService.batchRerunJobs(ids);
        return Result.ok();
    }

    @DeleteMapping("/job/batch-delete")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "批量删除作业监控", type = "DELETE")
    public Result<Void> batchDeleteJobExecutions(@RequestBody List<String> ids) {
        monitorService.batchDeleteJobExecutions(ids);
        return Result.ok();
    }

    @DeleteMapping("/job/{executionId}")
    @RequirePermission("schedule:monitor:edit")
    @AuditLog(module = "调度监控", operation = "删除作业监控", type = "DELETE")
    public Result<Void> deleteJobExecution(@PathVariable("executionId") String executionId) {
        monitorService.deleteJobExecution(executionId);
        return Result.ok();
    }
}
