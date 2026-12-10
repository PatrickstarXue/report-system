package com.bank.report.sys.controller;

import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.sys.dto.AuditLogQuery;
import com.bank.report.sys.entity.SysAuditLog;
import com.bank.report.sys.entity.SysLoginLog;
import com.bank.report.sys.service.SysAuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计日志接口
 */
@RestController
@RequestMapping("/api/system/audit")
public class SysAuditController {

    @Autowired
    private SysAuditService auditService;

    @GetMapping("/page")
    @RequirePermission("system:audit:list")
    public Result<PageResult<SysAuditLog>> pageAudit(@ModelAttribute AuditLogQuery query) {
        return Result.ok(auditService.pageAudit(query));
    }

    @GetMapping("/login/page")
    @RequirePermission("system:audit:list")
    public Result<PageResult<SysLoginLog>> pageLogin(@ModelAttribute AuditLogQuery query) {
        return Result.ok(auditService.pageLogin(query));
    }
}
