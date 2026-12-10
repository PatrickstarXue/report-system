package com.bank.report.system.workflow.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.workflow.dto.InstanceQuery;
import com.bank.report.system.workflow.dto.ProcessDetailVO;
import com.bank.report.system.workflow.entity.WfInstance;
import com.bank.report.system.workflow.service.WfInstanceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workflow/instance")
public class WfInstanceController {

    @Autowired private WfInstanceService instanceService;

    @GetMapping("/page")
    @RequirePermission("workflow:instance:list")
    public Result<PageResult<WfInstance>> page(@ModelAttribute InstanceQuery query) {
        return Result.ok(instanceService.page(query));
    }

    @GetMapping("/by-biz")
    @RequirePermission("workflow:instance:list")
    public Result<WfInstance> byBiz(@RequestParam String bizId) {
        return Result.ok(instanceService.currentByBiz(bizId));
    }

    @GetMapping("/{id}")
    @RequirePermission("workflow:instance:list")
    public Result<ProcessDetailVO> detail(@PathVariable("id") String id) {
        return Result.ok(instanceService.detail(id));
    }

    @PostMapping("/start")
    @RequirePermission("workflow:instance:edit")
    @AuditLog(module = "审批流", operation = "发起流程", type = "INSERT")
    public Result<String> start(@RequestParam String defCode, @RequestParam String bizId,
                                @RequestParam(required = false) String bizType,
                                @RequestParam(required = false) String title) {
        return Result.ok(instanceService.start(defCode, bizId, bizType, title, null, null));
    }

    @PostMapping("/{id}/cancel")
    @RequirePermission("workflow:instance:edit")
    @AuditLog(module = "审批流", operation = "撤销流程", type = "UPDATE")
    public Result<Void> cancel(@PathVariable("id") String id, @RequestParam(required = false) String reason) {
        instanceService.cancel(id, reason);
        return Result.ok();
    }
}
