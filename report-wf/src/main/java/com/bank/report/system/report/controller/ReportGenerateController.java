package com.bank.report.system.report.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.system.report.dto.ReportGenerateItem;
import com.bank.report.system.report.dto.ReportGenerateRunRequest;
import com.bank.report.system.report.dto.ReportGenerateRunResult;
import com.bank.report.system.report.service.ReportGenerateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 报表生成：当前模块 + 期次，调用对应数据加工存储过程 */
@RestController
@RequestMapping("/api/report/generate")
public class ReportGenerateController {

    @Autowired private ReportGenerateService generateService;

    @GetMapping("/list")
    @RequirePermission("module:collect:report")
    public Result<List<ReportGenerateItem>> list(@RequestParam String moduleId, @RequestParam String period) {
        return Result.ok(generateService.list(moduleId, period));
    }

    @PostMapping("/run")
    @RequirePermission("module:collect:report")
    @AuditLog(module = "报表生成", operation = "生成报表数据", type = "UPDATE")
    public Result<List<ReportGenerateRunResult>> run(@RequestBody ReportGenerateRunRequest request) {
        return Result.ok(generateService.run(request.getModuleId(), request.getModelIds(),
                request.getPeriod(), request.isConfirm(), request.isCreateTodo()));
    }
}
