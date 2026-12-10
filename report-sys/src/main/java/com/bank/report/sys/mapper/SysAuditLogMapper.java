package com.bank.report.sys.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.sys.entity.SysAuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审计日志 Mapper
 */
@Mapper
public interface SysAuditLogMapper extends BaseMapper<SysAuditLog> {
}
