package com.bank.report.system.validation.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.report.dto.ExportFile;
import com.bank.report.system.validation.dto.PeriodValidationRequest;
import com.bank.report.system.validation.dto.PeriodValidationResult;
import com.bank.report.system.validation.dto.RealtimeRequest;
import com.bank.report.system.validation.dto.ResultQuery;
import com.bank.report.system.validation.dto.ValidationFailureVO;
import com.bank.report.system.validation.dto.ValidationResultVO;
import com.bank.report.system.validation.dto.ValidationQuery;
import com.bank.report.system.validation.dto.ValidationRunRequest;
import com.bank.report.system.validation.entity.ValidationResult;
import com.bank.report.system.validation.entity.ValidationTask;
import com.bank.report.system.validation.service.ValidationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/validation")
public class ValidationController {

    @Autowired
    private ValidationService validationService;

    @PostMapping("/run")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "统一校验", operation = "执行批量校验", type = "OTHER")
    public Result<ValidationTask> run(@RequestBody ValidationRunRequest request) {
        return Result.ok(validationService.run(request));
    }

    @PostMapping("/task/page")
    @RequirePermission("report:batch:list")
    public Result<PageResult<ValidationTask>> taskPage(@RequestBody ValidationQuery query) {
        return Result.ok(validationService.taskPage(query));
    }

    @PostMapping("/result/page")
    @RequirePermission("report:batch:list")
    public Result<PageResult<ValidationResultVO>> resultPage(@RequestBody ResultQuery query) {
        return Result.ok(validationService.resultPage(query));
    }

    @PostMapping("/realtime")
    @RequirePermission("report:batch:edit")
    public Result<List<ValidationResult>> realtime(@RequestBody RealtimeRequest request) {
        return Result.ok(validationService.realtime(request));
    }

    @GetMapping("/realtime/list")
    @RequirePermission("report:batch:list")
    public Result<List<ValidationResult>> realtimeList(@RequestParam String dataId) {
        return Result.ok(validationService.realtimeResults(dataId));
    }

    @PostMapping("/result/{id}/handle")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "统一校验", operation = "处理校验结果", type = "UPDATE")
    public Result<Void> handle(@PathVariable("id") String id, @RequestBody Map<String, String> body) {
        validationService.handle(id, body.get("status"));
        return Result.ok();
    }

    /** 待办批量校验：按「报表 + 期次」执行该表全部启用规则 */
    @PostMapping("/period/run")
    @AuditLog(module = "统一校验", operation = "报表期次校验", type = "OTHER")
    public Result<List<PeriodValidationResult>> runForPeriods(@RequestBody PeriodValidationRequest request) {
        return Result.ok(validationService.runForPeriods(request));
    }

    /** 查看某报表某期次未通过明细 */
    @GetMapping("/period/failures")
    public Result<List<ValidationResult>> periodFailures(@RequestParam String modelId, @RequestParam String period) {
        return Result.ok(validationService.periodFailures(modelId, period));
    }

    /** 校验结果明细：该规则命中的全部不通过记录 */
    @GetMapping("/result/{id}/failures")
    @RequirePermission("report:batch:list")
    public Result<ValidationFailureVO> failures(@PathVariable("id") String id) {
        return Result.ok(validationService.validationFailures(id));
    }

    /** 下载校验不通过明细（Excel） */
    @GetMapping("/result/{id}/failures/export")
    @RequirePermission("report:batch:list")
    @AuditLog(module = "统一校验", operation = "下载校验不通过明细", type = "QUERY")
    public ResponseEntity<byte[]> exportFailures(@PathVariable("id") String id) throws java.io.UnsupportedEncodingException {
        ExportFile file = validationService.exportFailures(id);
        String encoded = URLEncoder.encode(file.getFileName(), "UTF-8").replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.getContentType()));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded);
        headers.setContentLength(file.getContent() == null ? 0 : file.getContent().length);
        return new ResponseEntity<>(file.getContent(), headers, HttpStatus.OK);
    }

    /** 当前模块已有数据的期次列表，供校验结果页期数筛选 */
    @GetMapping("/periods")
    @RequirePermission("report:batch:list")
    public Result<List<String>> periods(@RequestParam String moduleId) {
        return Result.ok(validationService.periods(moduleId));
    }
}
