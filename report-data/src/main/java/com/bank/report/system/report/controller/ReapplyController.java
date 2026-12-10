package com.bank.report.system.report.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.report.dto.ReapplyQuery;
import com.bank.report.system.report.dto.ReapplyRunRequest;
import com.bank.report.system.report.dto.ReapplyVO;
import com.bank.report.system.report.service.ReapplyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/report/reapply")
public class ReapplyController {

    @Autowired private ReapplyService reapplyService;

    @GetMapping("/page")
    @RequirePermission("module:collect:report")
    public Result<PageResult<ReapplyVO>> page(@ModelAttribute ReapplyQuery query) {
        return Result.ok(reapplyService.page(query));
    }

    @PostMapping("/run")
    @RequirePermission("module:collect:report")
    @AuditLog(module = "重报申请", operation = "发起重报", type = "UPDATE")
    public Result<Integer> run(@RequestBody ReapplyRunRequest request) {
        return Result.ok(reapplyService.reapply(request.getModelId(), request.getPeriod()));
    }
}
