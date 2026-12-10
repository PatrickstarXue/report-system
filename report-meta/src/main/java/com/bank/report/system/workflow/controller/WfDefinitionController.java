package com.bank.report.system.workflow.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.workflow.dto.DefinitionQuery;
import com.bank.report.system.workflow.dto.DefinitionSaveRequest;
import com.bank.report.system.workflow.entity.WfDefinition;
import com.bank.report.system.workflow.entity.WfNode;
import com.bank.report.system.workflow.entity.WfVersion;
import com.bank.report.system.workflow.service.WfDefinitionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/workflow/definition")
public class WfDefinitionController {

    @Autowired private WfDefinitionService definitionService;

    @GetMapping("/page")
    @RequirePermission("workflow:definition:list")
    public Result<PageResult<WfDefinition>> page(@ModelAttribute DefinitionQuery query) {
        return Result.ok(definitionService.page(query));
    }

    @GetMapping("/list-enabled")
    @RequirePermission("workflow:definition:list")
    public Result<List<WfDefinition>> listEnabled() {
        return Result.ok(definitionService.list(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<WfDefinition>()
                .eq("STATUS", "ENABLED").orderByAsc("DEF_CODE")));
    }

    @GetMapping("/{id}")
    @RequirePermission("workflow:definition:list")
    public Result<WfDefinition> detail(@PathVariable("id") String id) {
        return Result.ok(definitionService.getById(id));
    }

    @GetMapping("/{id}/nodes")
    @RequirePermission("workflow:definition:list")
    public Result<List<WfNode>> nodes(@PathVariable("id") String id) {
        return Result.ok(definitionService.nodes(id));
    }

    @GetMapping("/{id}/versions")
    @RequirePermission("workflow:definition:list")
    public Result<List<WfVersion>> versions(@PathVariable("id") String id) {
        return Result.ok(definitionService.versions(id));
    }

    @PostMapping
    @RequirePermission("workflow:definition:edit")
    @AuditLog(module = "审批流", operation = "创建流程定义", type = "INSERT")
    public Result<String> create(@RequestBody @Valid DefinitionSaveRequest request) {
        return Result.ok(definitionService.create(request));
    }

    @PutMapping
    @RequirePermission("workflow:definition:edit")
    @AuditLog(module = "审批流", operation = "修改流程定义", type = "UPDATE")
    public Result<Void> update(@RequestBody @Valid DefinitionSaveRequest request) {
        definitionService.update(request);
        return Result.ok();
    }

    @PostMapping("/{id}/publish")
    @RequirePermission("workflow:definition:edit")
    @AuditLog(module = "审批流", operation = "发布流程版本", type = "UPDATE")
    public Result<String> publish(@PathVariable("id") String id, @RequestParam(required = false) String description) {
        return Result.ok(definitionService.publish(id, description));
    }

    @PostMapping("/{id}/toggle")
    @RequirePermission("workflow:definition:edit")
    @AuditLog(module = "审批流", operation = "启停流程定义", type = "UPDATE")
    public Result<Void> toggle(@PathVariable("id") String id, @RequestParam String status) {
        definitionService.toggle(id, status);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("workflow:definition:edit")
    @AuditLog(module = "审批流", operation = "删除流程定义", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        definitionService.removeById(id);
        return Result.ok();
    }
}
