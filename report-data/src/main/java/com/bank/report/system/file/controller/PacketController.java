package com.bank.report.system.file.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.system.file.dto.PacketBatchDownloadRequest;
import com.bank.report.system.file.dto.PacketGenerateRequest;
import com.bank.report.system.file.dto.PacketGenerateResult;
import com.bank.report.system.file.dto.PacketQuery;
import com.bank.report.system.file.dto.PacketRowVO;
import com.bank.report.system.file.service.PacketService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 报送报文：按期次查看解锁状态、生成报文、批量下载 */
@RestController
@RequestMapping("/api/file/packet")
public class PacketController {

    @Autowired private PacketService packetService;

    @PostMapping("/page")
    @RequirePermission("file:query")
    public Result<PageResult<PacketRowVO>> page(@RequestBody PacketQuery query) {
        return Result.ok(packetService.page(query));
    }

    @PostMapping("/generate")
    @RequirePermission("file:upload")
    @AuditLog(module = "文件与报文", operation = "生成报文", type = "INSERT")
    public Result<List<PacketGenerateResult>> generate(@RequestBody PacketGenerateRequest request) {
        return Result.ok(packetService.generate(request));
    }

    @PostMapping("/batch-download")
    @RequirePermission("file:download")
    @AuditLog(module = "文件与报文", operation = "批量下载报文", type = "QUERY")
    public ResponseEntity<byte[]> batchDownload(@RequestBody PacketBatchDownloadRequest request) {
        byte[] zip = packetService.batchDownload(request);
        String name = "报文_" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".zip";
        ContentDisposition cd = ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(zip);
    }
}
