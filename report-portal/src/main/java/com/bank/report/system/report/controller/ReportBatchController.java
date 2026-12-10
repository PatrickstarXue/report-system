package com.bank.report.system.report.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.report.dto.BatchCreateRequest;
import com.bank.report.system.report.dto.BatchQuery;
import com.bank.report.system.report.dto.TransitionRequest;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.entity.ReportStatus;
import com.bank.report.system.report.service.ReportBatchService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/report/batch")
public class ReportBatchController {

    @Autowired private ReportBatchService batchService;

    @PostMapping
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "报送管理", operation = "创建报送批次", type = "INSERT")
    public Result<String> create(@RequestBody @Validated BatchCreateRequest request) {
        return Result.ok(batchService.create(request));
    }

    @GetMapping("/page")
    @RequirePermission("report:batch:list")
    public Result<PageResult<ReportBatch>> page(@ModelAttribute BatchQuery query) {
        return Result.ok(batchService.page(query));
    }

    @GetMapping("/{id}")
    @RequirePermission("report:batch:list")
    public Result<ReportBatch> detail(@PathVariable("id") String id) {
        return Result.ok(batchService.getById(id));
    }

    @PostMapping("/transition")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "报送管理", operation = "批次状态流转", type = "UPDATE")
    public Result<Void> transition(@RequestBody @Validated TransitionRequest request) {
        batchService.transition(request);
        return Result.ok();
    }

    @GetMapping("/{id}/status-flow")
    @RequirePermission("report:batch:list")
    public Result<List<ReportStatus>> statusFlow(@PathVariable("id") String id) {
        return Result.ok(batchService.statusFlow(id));
    }
}
