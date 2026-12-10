package com.bank.report.system.workflow.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.system.workflow.dto.ModuleWfConfigSaveRequest;
import com.bank.report.system.workflow.entity.ModuleWfConfig;
import com.bank.report.system.workflow.service.ModuleWfConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 模块审批流程配置接口
 */
@RestController
@RequestMapping("/api/workflow/module-config")
public class ModuleWfConfigController {

    @Autowired private ModuleWfConfigService service;

    @GetMapping("/{moduleId}")
    @RequirePermission("system:role:list")
    public Result<List<ModuleWfConfig>> list(@PathVariable("moduleId") String moduleId) {
        return Result.ok(service.list(moduleId));
    }

    @PutMapping
    @RequirePermission("system:role:grant")
    @AuditLog(module = "流程管理", operation = "配置模块审批流程", type = "UPDATE")
    public Result<Void> save(@RequestBody @Validated ModuleWfConfigSaveRequest request) {
        service.save(request);
        return Result.ok();
    }
}
