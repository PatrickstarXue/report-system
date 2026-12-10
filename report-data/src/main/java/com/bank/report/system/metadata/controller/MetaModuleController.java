package com.bank.report.system.metadata.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.metadata.dto.ModuleConfigVO;
import com.bank.report.system.metadata.dto.ModulePublishRequest;
import com.bank.report.system.metadata.dto.TableGenerateRequest;
import com.bank.report.system.metadata.entity.MetaModule;
import com.bank.report.system.metadata.service.MetaModuleService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/meta/module")
public class MetaModuleController {

    @Autowired
    private MetaModuleService moduleService;

    @GetMapping("/page")
    public Result<PageResult<MetaModule>> page(@RequestParam(defaultValue = "1") int pageNum,
                                               @RequestParam(defaultValue = "10") int pageSize) {
        IPage<MetaModule> p = moduleService.page(new Page<>(pageNum, pageSize));
        return Result.ok(PageResult.of(p));
    }

    @GetMapping("/{id}/config")
    public Result<ModuleConfigVO> config(@PathVariable("id") String id) {
        return Result.ok(moduleService.config(id));
    }

    @PostMapping
    @RequirePermission("meta:module:edit")
    @AuditLog(module = "元数据配置", operation = "保存模块", type = "UPDATE")
    public Result<Void> save(@RequestBody MetaModule module) {
        moduleService.saveModule(module);
        return Result.ok();
    }

    @PostMapping("/publish")
    @RequirePermission("meta:module:edit")
    @AuditLog(module = "元数据配置", operation = "发布模块", type = "UPDATE")
    public Result<Void> publish(@RequestBody ModulePublishRequest request) {
        moduleService.publish(request.getModuleId(), Boolean.TRUE.equals(request.getPublish()));
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("meta:module:edit")
    @AuditLog(module = "元数据配置", operation = "删除模块", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        moduleService.removeById(id);
        return Result.ok();
    }

    @PostMapping("/generate-table")
    @RequirePermission("meta:module:edit")
    @AuditLog(module = "元数据配置", operation = "动态建表", type = "UPDATE")
    public Result<Void> generateTable(@RequestBody TableGenerateRequest request) {
        moduleService.generateTable(request);
        return Result.ok();
    }
}
