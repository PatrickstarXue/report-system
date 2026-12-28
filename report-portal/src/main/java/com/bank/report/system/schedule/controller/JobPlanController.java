package com.bank.report.system.schedule.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.system.schedule.dto.PlanQuery;
import com.bank.report.system.schedule.entity.SysJobPlan;
import com.bank.report.system.schedule.service.JobPlanService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/schedule/plan")
public class JobPlanController {

    @Autowired
    private JobPlanService planService;

    @GetMapping("/page")
    @RequirePermission("menu:schedule:plan")
    public Result<PageResult<SysJobPlan>> page(PlanQuery query) {
        return Result.ok(planService.page(query));
    }

    @GetMapping("/{id}")
    @RequirePermission("menu:schedule:plan")
    public Result<SysJobPlan> detail(@PathVariable("id") String id) {
        SysJobPlan plan = planService.getById(id);
        if (plan == null) throw new BusinessException(ResultCode.DATA_NOT_FOUND, "计划不存在");
        return Result.ok(plan);
    }

    @PostMapping
    @RequirePermission("schedule:plan:edit")
    @AuditLog(module = "数据调度", operation = "保存计划", type = "UPDATE")
    public Result<Void> save(@RequestBody SysJobPlan plan) {
        planService.savePlan(plan);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("schedule:plan:edit")
    @AuditLog(module = "数据调度", operation = "删除计划", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        planService.removeById(id);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @RequirePermission("schedule:plan:edit")
    @AuditLog(module = "数据调度", operation = "启停计划", type = "UPDATE")
    public Result<Void> toggle(@PathVariable("id") String id, @RequestParam("status") Integer status) {
        planService.toggle(id, status);
        return Result.ok();
    }

    @PostMapping("/{id}/execute")
    @RequirePermission("schedule:plan:execute")
    @AuditLog(module = "数据调度", operation = "手动执行计划", type = "OTHER")
    public Result<String> execute(@PathVariable("id") String id) {
        return Result.ok(planService.execute(id));
    }

    @PostMapping("/{id}/copy")
    @RequirePermission("schedule:plan:copy")
    @AuditLog(module = "数据调度", operation = "复制计划", type = "UPDATE")
    public Result<String> copy(@PathVariable("id") String id) {
        return Result.ok(planService.copy(id));
    }
}
