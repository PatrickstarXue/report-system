package com.bank.report.system.file.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.file.dto.FileMetaVO;
import com.bank.report.system.file.dto.FileQuery;
import com.bank.report.system.file.service.FileManageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** 文件与报文管理：上传、查询、下载、校验、删除 */
@RestController
@RequestMapping("/api/file")
public class FileController {

    @Autowired private FileManageService fileManageService;

    /** 上传。文件走 multipart，其余字段用表单参数 */
    @PostMapping("/upload")
    @RequirePermission("file:upload")
    @AuditLog(module = "文件与报文", operation = "上传文件", type = "INSERT")
    public Result<FileMetaVO> upload(@RequestParam String moduleId,
                                     @RequestParam(required = false) String period,
                                     @RequestParam(required = false) String fileType,
                                     @RequestParam(required = false) String remark,
                                     @RequestParam("file") MultipartFile file) throws IOException {
        return Result.ok(fileManageService.upload(moduleId, period, fileType, remark, file));
    }

    @PostMapping("/page")
    @RequirePermission("file:query")
    public Result<PageResult<FileMetaVO>> page(@RequestBody FileQuery query) {
        return Result.ok(fileManageService.page(query));
    }

    @GetMapping("/{id}")
    @RequirePermission("file:query")
    public Result<FileMetaVO> detail(@PathVariable String id) {
        return Result.ok(fileManageService.get(id));
    }

    /** 下载：直接返回文件流，文件名按原始名给出 */
    @GetMapping("/{id}/download")
    @RequirePermission("file:download")
    @AuditLog(module = "文件与报文", operation = "下载文件", type = "QUERY")
    public ResponseEntity<Resource> download(@PathVariable String id) {
        Path path = fileManageService.resolveForDownload(id);
        FileMetaVO meta = fileManageService.get(id);
        String fileName = meta.getOriginName() == null ? path.getFileName().toString() : meta.getOriginName();

        ContentDisposition cd = ContentDisposition.attachment()
                .filename(fileName, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(path));
    }

    /** 完整性校验：重算 SM3 与库内比对，回写状态 */
    @PostMapping("/{id}/verify")
    @RequirePermission("file:query")
    @AuditLog(module = "文件与报文", operation = "校验文件完整性", type = "UPDATE")
    public Result<FileMetaVO> verify(@PathVariable String id) throws IOException {
        return Result.ok(fileManageService.verify(id));
    }

    /**
     * 删除。
     *
     * @param removeEntity 是否同时删除磁盘实体，默认 true
     */
    @PostMapping("/{id}/delete")
    @RequirePermission("file:delete")
    @AuditLog(module = "文件与报文", operation = "删除文件", type = "DELETE")
    public Result<Void> delete(@PathVariable String id,
                               @RequestParam(defaultValue = "true") boolean removeEntity) {
        fileManageService.delete(id, removeEntity);
        return Result.ok(null);
    }
}
