package com.bank.report.sys.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.sys.service.CodeMappingService;
import com.bank.report.sys.service.ReportDictService;
import com.bank.report.sys.service.UpstreamDictService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.List;
import java.util.Map;

/**
 * 数据字典三大分区接口：报表字典 / 映射字典 / 上游系统字典。
 */
@RestController
@RequestMapping("/api/system/dict-data")
public class DictDataController {

    @Autowired private ReportDictService reportDictService;
    @Autowired private CodeMappingService codeMappingService;
    @Autowired private UpstreamDictService upstreamDictService;

    // ---------------- 报表字典 ----------------
    @GetMapping("/report/page")
    public Result<PageResult<Map<String, Object>>> reportPage(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String filters,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder) {
        return Result.ok(reportDictService.page(pageNum, pageSize, keyword, filters, sortField, sortOrder));
    }

    @GetMapping("/report/column-values")
    public Result<List<String>> reportColumnValues(
            @RequestParam String field,
            @RequestParam(required = false) String keyword) {
        return Result.ok(reportDictService.columnValues(field, keyword));
    }

    @GetMapping("/report/last-sync")
    public Result<Map<String, Object>> reportLastSync() {
        return Result.ok(reportDictService.lastSync());
    }

    @PostMapping("/report/sync")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "同步报表字典", type = "UPDATE")
    public Result<Integer> reportSync() {
        return Result.ok(reportDictService.sync());
    }

    @GetMapping("/report/export")
    public ResponseEntity<byte[]> reportExport(@RequestParam(required = false) String keyword) {
        byte[] data = reportDictService.export(keyword);
        String name;
        try {
            name = URLEncoder.encode("报表字典.xlsx", "UTF-8");
        } catch (UnsupportedEncodingException e) {
            name = "report_dict.xlsx";
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    // ---------------- 映射字典 ----------------
    @GetMapping("/mapping/page")
    public Result<PageResult<Map<String, Object>>> mappingPage(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String tagSysId,
            @RequestParam(required = false) String codeType,
            @RequestParam(required = false) String filters,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortOrder) {
        return Result.ok(codeMappingService.page(pageNum, pageSize, keyword, tagSysId, codeType,
                filters, sortField, sortOrder));
    }

    @GetMapping("/mapping/column-values")
    public Result<List<String>> mappingColumnValues(
            @RequestParam String field,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String tagSysId,
            @RequestParam(required = false) String codeType) {
        return Result.ok(codeMappingService.columnValues(field, keyword, tagSysId, codeType));
    }

    @GetMapping("/mapping/{id}")
    public Result<Map<String, Object>> mappingGet(@PathVariable("id") String id) {
        return Result.ok(codeMappingService.get(id));
    }

    @PostMapping("/mapping")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "保存映射字典", type = "UPDATE")
    public Result<Void> mappingSave(@RequestBody Map<String, Object> data) {
        codeMappingService.save(data);
        return Result.ok();
    }

    @DeleteMapping("/mapping/{id}")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "删除映射字典", type = "DELETE")
    public Result<Void> mappingDelete(@PathVariable("id") String id) {
        codeMappingService.delete(id);
        return Result.ok();
    }

    // ---------------- 上游系统字典 ----------------
    @PostMapping("/upstream/upload")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "上传上游系统字典", type = "INSERT")
    public Result<List<Map<String, Object>>> upstreamUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String sysName) {
        String n = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (n.endsWith(".zip")) return Result.ok(upstreamDictService.uploadZip(file));
        return Result.ok(java.util.Collections.singletonList(upstreamDictService.uploadSingle(file, sysName)));
    }

    @GetMapping("/upstream/systems")
    public Result<List<String>> upstreamSystems() {
        return Result.ok(upstreamDictService.systems());
    }

    @GetMapping("/upstream/files")
    public Result<List<Map<String, Object>>> upstreamFiles(@RequestParam(required = false) String sysName) {
        return Result.ok(upstreamDictService.files(sysName));
    }

    @GetMapping("/upstream/sheets")
    public Result<List<Map<String, Object>>> upstreamSheets(@RequestParam("fileId") String fileId) {
        return Result.ok(upstreamDictService.sheets(fileId));
    }

    @GetMapping("/upstream/rows")
    public Result<List<Map<String, Object>>> upstreamRows(
            @RequestParam("fileId") String fileId,
            @RequestParam(required = false) String sheetName,
            @RequestParam(required = false) Integer limit) {
        return Result.ok(upstreamDictService.rows(fileId, sheetName, limit));
    }

    @DeleteMapping("/upstream/{fileId}")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "删除上游系统字典", type = "DELETE")
    public Result<Void> upstreamDelete(@PathVariable("fileId") String fileId) {
        upstreamDictService.delete(fileId);
        return Result.ok();
    }
}
