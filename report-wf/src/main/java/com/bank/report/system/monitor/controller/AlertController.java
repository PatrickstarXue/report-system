package com.bank.report.system.monitor.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.monitor.dto.AlertQuery;
import com.bank.report.system.monitor.entity.Alert;
import com.bank.report.system.monitor.entity.AlertRule;
import com.bank.report.system.monitor.service.AlertService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 监控预警：记录查询、处理、指标配置、手动扫描 */
@RestController
@RequestMapping("/api/monitor/alert")
public class AlertController {

    @Autowired private AlertService alertService;

    @PostMapping("/page")
    @RequirePermission("monitor:alert:query")
    public Result<PageResult<Alert>> page(@RequestBody AlertQuery query) {
        return Result.ok(alertService.page(query));
    }

    @GetMapping("/statistics")
    @RequirePermission("monitor:alert:query")
    public Result<Map<String, Object>> statistics() {
        return Result.ok(alertService.statistics());
    }

    @GetMapping("/{id}")
    @RequirePermission("monitor:alert:query")
    public Result<Alert> detail(@PathVariable String id) {
        return Result.ok(alertService.get(id));
    }

    @PostMapping("/{id}/handle")
    @RequirePermission("monitor:alert:handle")
    @AuditLog(module = "监控预警", operation = "处理预警", type = "UPDATE")
    public Result<Void> handle(@PathVariable String id,
                               @RequestParam String status,
                               @RequestParam(required = false) String remark) {
        alertService.handle(id, status, remark);
        return Result.ok();
    }

    @PostMapping("/batch-handle")
    @RequirePermission("monitor:alert:handle")
    @AuditLog(module = "监控预警", operation = "批量处理预警", type = "UPDATE")
    public Result<Integer> batchHandle(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<String> ids = (List<String>) body.get("ids");
        return Result.ok(alertService.batchHandle(ids, str(body.get("status")), str(body.get("remark"))));
    }

    @PostMapping("/{id}/delete")
    @RequirePermission("monitor:alert:handle")
    @AuditLog(module = "监控预警", operation = "删除预警", type = "DELETE")
    public Result<Void> delete(@PathVariable String id) {
        alertService.delete(id);
        return Result.ok();
    }

    // ---------- 指标配置 ----------

    @GetMapping("/rules")
    @RequirePermission("monitor:alert:query")
    public Result<List<AlertRule>> rules() {
        return Result.ok(alertService.rules());
    }

    @GetMapping("/indicator-options")
    @RequirePermission("monitor:alert:query")
    public Result<List<Map<String, Object>>> indicatorOptions() {
        return Result.ok(alertService.indicatorOptions());
    }

    @PostMapping("/rules/save")
    @RequirePermission("monitor:alert:rule")
    @AuditLog(module = "监控预警", operation = "修改预警指标", type = "UPDATE")
    public Result<Void> saveRule(@RequestBody AlertRule rule) {
        alertService.updateRule(rule);
        return Result.ok();
    }

    // ---------- 扫描 ----------

    @PostMapping("/scan")
    @RequirePermission("monitor:alert:scan")
    @AuditLog(module = "监控预警", operation = "手动扫描预警", type = "OTHER")
    public Result<Map<String, Object>> scan() {
        return Result.ok(alertService.scan());
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
