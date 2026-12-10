package com.bank.report.system.report.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.report.dto.DataQuery;
import com.bank.report.system.report.dto.DataSaveRequest;
import com.bank.report.system.report.dto.ExportFile;
import com.bank.report.system.report.dto.InitialCompareVO;
import com.bank.report.system.report.dto.InitialQuery;
import com.bank.report.system.report.dto.RecordCountCompareQuery;
import com.bank.report.system.report.dto.RecordCountCompareVO;
import com.bank.report.system.report.dto.ReportQuery;
import com.bank.report.system.report.dto.ReportTodoQuery;
import com.bank.report.system.report.dto.ReportTodoViewVO;
import com.bank.report.system.report.dto.TodoAddRequest;
import com.bank.report.system.report.dto.TodoDeleteRequest;
import com.bank.report.system.report.dto.TodoSaveRequest;
import com.bank.report.system.report.service.ReportDataService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/report/data")
public class ReportDataController {

    @Autowired private ReportDataService dataService;

    @PostMapping("/page")
    @RequirePermission("report:batch:list")
    public Result<PageResult<Map<String, Object>>> page(@RequestBody DataQuery query) {
        return Result.ok(dataService.page(query));
    }

    /**
     * 待办中直接查看报表数据：按模型 + 期次查询（存储过程按 LOAD_DT 产出，BATCH_ID 恒为空）。
     * 权限在服务层校验（实例任务处理人 / 表级 QUERY / 超管），故此处不加注解，仅要求登录。
     */
    @GetMapping("/todo-view")
    public Result<ReportTodoViewVO> todoView(@ModelAttribute ReportTodoQuery query) {
        return Result.ok(dataService.todoView(query));
    }

    /** 多字段筛选条件通过 JSON 提交 */
    @PostMapping("/todo-view")
    public Result<ReportTodoViewVO> todoViewPost(@RequestBody ReportTodoQuery query) {
        return Result.ok(dataService.todoView(query));
    }

    /** 待办报表数据修改保存：权限在服务层按 FILL / 超管校验 */
    @PostMapping("/todo-save")
    @AuditLog(module = "报送管理", operation = "修改待办报表数据", type = "UPDATE")
    public Result<Integer> todoSave(@RequestBody TodoSaveRequest request) {
        return Result.ok(dataService.todoSave(request));
    }

    /** 待办报表数据新增单条：权限在服务层按 FILL / 超管校验 */
    @PostMapping("/todo-add")
    @AuditLog(module = "报送管理", operation = "新增待办报表数据", type = "INSERT")
    public Result<Integer> todoAdd(@RequestBody TodoAddRequest request) {
        return Result.ok(dataService.todoAdd(request));
    }

    /** 待办/校验明细中删除单条报表数据：权限在服务层按 FILL / 超管校验 */
    @PostMapping("/todo-delete")
    @AuditLog(module = "报送管理", operation = "删除待办报表数据", type = "DELETE")
    public Result<Integer> todoDelete(@RequestBody TodoDeleteRequest request) {
        return Result.ok(dataService.todoDelete(request));
    }

    /** 报表查询：多条件筛选，权限在服务层按表级 QUERY 校验 */
    @PostMapping("/query")
    public Result<ReportTodoViewVO> query(@RequestBody ReportQuery query) {
        return Result.ok(dataService.query(query));
    }

    /** 记录数比对：同一张报表两个期次的数据行数，权限在服务层按表级 QUERY 校验 */
    @GetMapping("/count-compare")
    public Result<RecordCountCompareVO> countCompare(@ModelAttribute RecordCountCompareQuery query) {
        return Result.ok(dataService.countCompare(query));
    }

    /** 初始数据：按报表 + 期数 + 机构查询 _L 跑批完成态数据 */
    @GetMapping("/initial-view")
    public Result<ReportTodoViewVO> initialView(@ModelAttribute InitialQuery query) {
        return Result.ok(dataService.initialView(query));
    }

    /** 多字段筛选条件通过 JSON 提交 */
    @PostMapping("/initial-view")
    public Result<ReportTodoViewVO> initialViewPost(@RequestBody InitialQuery query) {
        return Result.ok(dataService.initialView(query));
    }

    /** 初始数据与同期同表报送数据的差异 */
    @GetMapping("/initial-compare")
    public Result<InitialCompareVO> initialCompare(@ModelAttribute InitialQuery query) {
        return Result.ok(dataService.initialCompare(query));
    }

    /** 恢复至跑批完成态：当期 _L 全量覆盖 _R */
    @PostMapping("/initial-reset")
    @AuditLog(module = "报送管理", operation = "初始化报表数据", type = "UPDATE")
    public Result<Integer> initialReset(@RequestBody InitialQuery query) {
        return Result.ok(dataService.initialReset(query));
    }

    /**
     * 批量下载报表数据：单张报表返回 Excel，多张打包为 zip。
     */
    @PostMapping("/export")
    @AuditLog(module = "报送管理", operation = "下载报表数据", type = "QUERY")
    public ResponseEntity<byte[]> export(@RequestBody ExportRequest request) throws java.io.UnsupportedEncodingException {
        ExportFile file = dataService.exportTasks(request == null ? null : request.getTaskIds());
        String encoded = URLEncoder.encode(file.getFileName(), "UTF-8").replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.getContentType()));
        headers.set(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded);
        headers.setContentLength(file.getContent() == null ? 0 : file.getContent().length);
        return new ResponseEntity<>(file.getContent(), headers, HttpStatus.OK);
    }

    /** 下载请求 */
    public static class ExportRequest {
        private List<String> taskIds;

        public List<String> getTaskIds() {
            return taskIds;
        }

        public void setTaskIds(List<String> taskIds) {
            this.taskIds = taskIds;
        }
    }

    @GetMapping("/detail")
    @RequirePermission("report:batch:list")
    public Result<Map<String, Object>> detail(@RequestParam String batchId,
                                              @RequestParam String modelId,
                                              @RequestParam String dataId) {
        return Result.ok(dataService.detail(batchId, modelId, dataId));
    }

    @PostMapping("/save")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "报送管理", operation = "保存报送数据", type = "UPDATE")
    public Result<String> save(@RequestBody @Validated DataSaveRequest request) {
        return Result.ok(dataService.save(request));
    }

    @DeleteMapping("/delete")
    @RequirePermission("report:batch:edit")
    @AuditLog(module = "报送管理", operation = "删除报送数据", type = "DELETE")
    public Result<Void> delete(@RequestParam String batchId,
                               @RequestParam String modelId,
                               @RequestParam String dataId) {
        dataService.delete(batchId, modelId, dataId);
        return Result.ok();
    }

    @PostMapping("/ensure-columns")
    @RequirePermission("report:batch:edit")
    public Result<Void> ensureColumns(@RequestParam String modelId) {
        dataService.ensureSystemColumns(modelId);
        return Result.ok();
    }
}
