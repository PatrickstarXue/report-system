package com.bank.report.system.schedule.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.schedule.dto.ExecutionQuery;
import com.bank.report.system.schedule.dto.JobQuery;
import com.bank.report.system.schedule.entity.SysJob;
import com.bank.report.system.schedule.entity.SysJobExecution;
import com.bank.report.system.schedule.service.JobService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/schedule/job")
public class JobController {

    @Autowired
    private JobService jobService;

    @GetMapping("/page")
    @RequirePermission("menu:schedule:job")
    public Result<PageResult<SysJob>> page(JobQuery query) {
        return Result.ok(jobService.page(query));
    }

    @GetMapping("/list")
    @RequirePermission("menu:schedule:job")
    public Result<java.util.List<SysJob>> list() {
        return Result.ok(jobService.list());
    }

    @PostMapping
    @RequirePermission("schedule:job:edit")
    @AuditLog(module = "数据调度", operation = "保存作业", type = "UPDATE")
    public Result<Void> save(@RequestBody SysJob job) {
        jobService.saveJob(job);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("schedule:job:edit")
    @AuditLog(module = "数据调度", operation = "删除作业", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        jobService.deleteJob(id);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @RequirePermission("schedule:job:edit")
    @AuditLog(module = "数据调度", operation = "启停作业", type = "UPDATE")
    public Result<Void> toggle(@PathVariable("id") String id, @RequestParam("status") Integer status) {
        jobService.toggle(id, status);
        return Result.ok();
    }

    @PostMapping("/{id}/execute")
    @RequirePermission("schedule:job:execute")
    @AuditLog(module = "数据调度", operation = "手动执行作业", type = "OTHER")
    public Result<String> execute(@PathVariable("id") String id) {
        return Result.ok(jobService.execute(id));
    }

    @GetMapping("/{id}/executions")
    @RequirePermission("menu:schedule:job")
    public Result<PageResult<SysJobExecution>> executions(@PathVariable("id") String id, ExecutionQuery query) {
        query.setJobId(id);
        return Result.ok(jobService.executions(query));
    }
}
