package com.bank.report.sys.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.sys.dto.AuditLogQuery;
import com.bank.report.sys.entity.SysAuditLog;
import com.bank.report.sys.entity.SysLoginLog;

/**
 * 审计日志服务
 */
public interface SysAuditService {

    PageResult<SysAuditLog> pageAudit(AuditLogQuery query);

    PageResult<SysLoginLog> pageLogin(AuditLogQuery query);

    /** 写入审计日志（供切面调用） */
    void record(SysAuditLog log);
}
