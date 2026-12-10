package com.bank.report.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.bank.report.system.entity.SysAuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审计日志 Mapper
 */
@Mapper
public interface SysAuditLogMapper extends BaseMapper<SysAuditLog> {
}
