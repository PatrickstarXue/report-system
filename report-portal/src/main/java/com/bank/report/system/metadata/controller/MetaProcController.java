package com.bank.report.system.metadata.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.system.metadata.entity.MetaProc;
import com.bank.report.system.metadata.service.MetaProcService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 加工配置：维护报表加工存储过程并关联报表模型 */
@RestController
@RequestMapping("/api/meta/proc")
@RequirePermission("menu:meta:proc")
public class MetaProcController {

    @Autowired
    private MetaProcService procService;

    @GetMapping("/list")
    public Result<List<MetaProc>> list(@RequestParam(required = false) String modelId,
                                       @RequestParam(required = false) String moduleId) {
        if (modelId != null && !modelId.trim().isEmpty()) {
            return Result.ok(procService.listWithModule(null).stream()
                    .filter(p -> modelId.equals(p.getModelId())).collect(java.util.stream.Collectors.toList()));
        }
        return Result.ok(procService.listWithModule(moduleId));
    }

    /** 补登记 GBase 中已存在但未登记到加工配置的存量过程 */
    @PostMapping("/sync-legacy")
    @RequirePermission("meta:proc:edit")
    public Result<Map<String, Object>> syncLegacy() {
        int synced = procService.syncLegacyProcs();
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("synced", synced);
        return Result.ok(data);
    }

    @GetMapping("/{id}")
    public Result<MetaProc> get(@PathVariable("id") String id) {
        return Result.ok(procService.getById(id));
    }

    /** 保存定义；deploy=false 时仅存元数据，不执行 GBase DDL */
    @PostMapping
    @RequirePermission("meta:proc:edit")
    public Result<Void> save(@RequestBody MetaProc proc,
                             @RequestParam(defaultValue = "true") boolean deploy) {
        procService.saveProc(proc, deploy);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("meta:proc:edit")
    public Result<Void> delete(@PathVariable("id") String id) {
        procService.removeProc(id);
        return Result.ok();
    }

    /** 重新部署到 GBase */
    @PostMapping("/deploy/{id}")
    @RequirePermission("meta:proc:edit")
    public Result<Void> deploy(@PathVariable("id") String id) {
        procService.deploy(id);
        return Result.ok();
    }
}
