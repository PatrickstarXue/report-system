package com.bank.report.system.portal.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.system.portal.dto.*;
import com.bank.report.system.portal.service.PortalService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

/**
 * 门户总地图、动态菜单与模块工作区接口
 */
@RestController
@RequestMapping("/api/portal")
public class PortalController {

    @Autowired
    private PortalService portalService;

    @Autowired
    private com.bank.report.system.portal.service.PortalOverviewService portalOverviewService;

    @GetMapping("/map")
    @RequirePermission("portal:view")
    public Result<PortalMapVO> map() {
        return Result.ok(portalService.map());
    }

    /** 报送全景：领导视角的模块 / 人员 / 当期进度 */
    @GetMapping("/overview")
    @RequirePermission("portal:view")
    public Result<PortalOverviewVO> overview() {
        return Result.ok(portalOverviewService.overview());
    }

    @GetMapping("/my-menu")
    public Result<List<MenuNode>> myMenu() {
        return Result.ok(portalService.myMenu());
    }

    @GetMapping("/module/{moduleCode}/workbench")
    public Result<ModuleWorkbenchVO> workbench(@PathVariable("moduleCode") String moduleCode) {
        return Result.ok(portalService.workbench(moduleCode));
    }

    @GetMapping("/module/id/{moduleId}/workbench")
    public Result<ModuleWorkbenchVO> workbenchById(@PathVariable("moduleId") String moduleId) {
        return Result.ok(portalService.workbenchById(moduleId));
    }

    @GetMapping("/module-functions")
    @RequirePermission("portal:func:config")
    public Result<List<ModuleWorkbenchVO>> moduleFunctions() {
        return Result.ok(portalService.moduleFunctions());
    }

    @PutMapping("/module-functions")
    @RequirePermission("portal:func:config")
    @AuditLog(module = "门户配置", operation = "保存模块功能搭配", type = "UPDATE")
    public Result<Void> saveModuleFunctions(@RequestBody @Valid ModuleFuncSaveRequest request) {
        portalService.saveModuleFunctions(request);
        return Result.ok();
    }

    @GetMapping("/module-functions/usage")
    @RequirePermission("portal:func:config")
    public Result<List<String>> moduleFuncUsage(@RequestParam String moduleId, @RequestParam String funcId) {
        return Result.ok(portalService.moduleFuncUsage(moduleId, funcId));
    }

    @PostMapping("/report/initial-data/generate")
    @RequirePermission("module:collect:report")
    @AuditLog(module = "数据采集", operation = "生成初始填报数据", type = "INSERT")
    public Result<Integer> generateInitialData(@RequestBody @Valid InitialDataGenerateRequest request) {
        return Result.ok(portalService.generateInitialData(request));
    }
}
