package com.bank.report.system.monitor.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.monitor.dto.ErrorQuery;
import com.bank.report.system.monitor.entity.ReportError;
import com.bank.report.system.monitor.service.ErrorHandleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 差错处理：登记、指派、处理、关闭 */
@RestController
@RequestMapping("/api/monitor/error")
public class ErrorHandleController {

    @Autowired private ErrorHandleService errorHandleService;

    @PostMapping("/page")
    @RequirePermission("monitor:error:query")
    public Result<PageResult<ReportError>> page(@RequestBody ErrorQuery query) {
        return Result.ok(errorHandleService.page(query));
    }

    @GetMapping("/statistics")
    @RequirePermission("monitor:error:query")
    public Result<Map<String, Object>> statistics() {
        return Result.ok(errorHandleService.statistics());
    }

    @GetMapping("/{id}")
    @RequirePermission("monitor:error:query")
    public Result<ReportError> detail(@PathVariable String id) {
        return Result.ok(errorHandleService.get(id));
    }

    @PostMapping("/create")
    @RequirePermission("monitor:error:edit")
    @AuditLog(module = "差错处理", operation = "登记差错", type = "INSERT")
    public Result<ReportError> create(@RequestBody ReportError error) {
        return Result.ok(errorHandleService.create(error));
    }

    @PostMapping("/{id}/assign")
    @RequirePermission("monitor:error:handle")
    @AuditLog(module = "差错处理", operation = "指派差错", type = "UPDATE")
    public Result<Void> assign(@PathVariable String id, @RequestBody Map<String, Object> body) {
        errorHandleService.assign(id, str(body.get("assigneeId")),
                str(body.get("assigneeName")), str(body.get("remark")));
        return Result.ok();
    }

    @PostMapping("/{id}/resolve")
    @RequirePermission("monitor:error:handle")
    @AuditLog(module = "差错处理", operation = "处理差错", type = "UPDATE")
    public Result<Void> resolve(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        errorHandleService.resolve(id, body == null ? null : str(body.get("remark")));
        return Result.ok();
    }

    @PostMapping("/{id}/close")
    @RequirePermission("monitor:error:handle")
    @AuditLog(module = "差错处理", operation = "关闭差错", type = "UPDATE")
    public Result<Void> close(@PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        errorHandleService.close(id, body == null ? null : str(body.get("remark")));
        return Result.ok();
    }

    @PostMapping("/batch-close")
    @RequirePermission("monitor:error:handle")
    @AuditLog(module = "差错处理", operation = "批量关闭差错", type = "UPDATE")
    public Result<Integer> batchClose(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<String> ids = (List<String>) body.get("ids");
        return Result.ok(errorHandleService.batchClose(ids, str(body.get("remark"))));
    }

    @PostMapping("/{id}/delete")
    @RequirePermission("monitor:error:edit")
    @AuditLog(module = "差错处理", operation = "删除差错", type = "DELETE")
    public Result<Void> delete(@PathVariable String id) {
        errorHandleService.delete(id);
        return Result.ok();
    }

    /** 校验结果转差错：按报表 + 期次批量登记未处理的不通过明细 */
    @PostMapping("/sync-from-validation")
    @RequirePermission("monitor:error:edit")
    @AuditLog(module = "差错处理", operation = "校验结果转差错", type = "INSERT")
    public Result<Integer> syncFromValidation(@RequestBody Map<String, Object> body) {
        return Result.ok(errorHandleService.syncFromValidation(
                str(body.get("modelId")), str(body.get("period"))));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
