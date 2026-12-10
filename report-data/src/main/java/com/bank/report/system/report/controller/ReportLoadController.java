package com.bank.report.system.report.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.common.api.ResultCode;
import com.bank.report.system.report.entity.ReportBatch;
import com.bank.report.system.report.mapper.ReportBatchMapper;
import com.bank.report.system.report.service.ReportLoadService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** GBase 业务库 LOAD→REPORT 装载接口 */
@RestController
@RequestMapping("/api/report/load")
public class ReportLoadController {

    @Autowired private ReportLoadService loadService;
    @Autowired private ReportBatchMapper batchMapper;

    /** 导入真实跑批数据到 LOAD 表并装载到 REPORT（LOAD_ID 取批次期次） */
    @PostMapping("/import")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "报送管理", operation = "导入跑批数据并装载", type = "INSERT")
    public Result<Integer> importRows(@RequestParam String batchId,
                                      @RequestParam String modelId,
                                      @RequestBody List<Map<String, Object>> rows) {
        ReportBatch batch = batchMapper.selectById(batchId);
        if (batch == null) return Result.fail(ResultCode.PARAM_ERROR, "报送批次不存在");
        return Result.ok(loadService.importRows(batchId, modelId, batch.getPeriod(), rows));
    }

    /**
     * 调用数据加工存储过程：按数据日期写死产出当期报表数据并挂到当前批次。
     * dataDate 不传时按批次期次转换（6位期次取月末，8位直接转换）。
     */
    @PostMapping("/proc")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "报送管理", operation = "执行数据加工存储过程", type = "UPDATE")
    public Result<Integer> callProc(@RequestParam String batchId,
                                    @RequestParam String modelId,
                                    @RequestParam(required = false) String dataDate) {
        ReportBatch batch = batchMapper.selectById(batchId);
        if (batch == null) return Result.fail(ResultCode.PARAM_ERROR, "报送批次不存在");
        String date = dataDate;
        if (date == null || date.trim().isEmpty()) {
            String p = batch.getPeriod();
            if (p != null && p.matches("\\d{6}")) {
                java.time.YearMonth ym = java.time.YearMonth.of(
                        Integer.parseInt(p.substring(0, 4)), Integer.parseInt(p.substring(4, 6)));
                date = ym.atEndOfMonth().toString();
            } else if (p != null && p.matches("\\d{8}")) {
                date = p.substring(0, 4) + "-" + p.substring(4, 6) + "-" + p.substring(6, 8);
            } else {
                date = p;
            }
        }
        return Result.ok(loadService.callProcedure(batchId, modelId, date));
    }
}
