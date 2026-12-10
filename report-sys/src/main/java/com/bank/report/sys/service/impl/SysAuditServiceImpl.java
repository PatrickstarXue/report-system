package com.bank.report.sys.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.bank.report.common.api.PageResult;
import com.bank.report.sys.dto.AuditLogQuery;
import com.bank.report.sys.entity.SysAuditLog;
import com.bank.report.sys.entity.SysLoginLog;
import com.bank.report.sys.mapper.SysAuditLogMapper;
import com.bank.report.sys.mapper.SysLoginLogMapper;
import com.bank.report.sys.service.SysAuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 审计日志服务实现
 */
@Service
public class SysAuditServiceImpl implements SysAuditService {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private SysAuditLogMapper auditLogMapper;

    @Autowired
    private SysLoginLogMapper loginLogMapper;

    @Override
    public PageResult<SysAuditLog> pageAudit(AuditLogQuery query) {
        LambdaQueryWrapper<SysAuditLog> wrapper = Wrappers.<SysAuditLog>lambdaQuery();
        if (StringUtils.hasText(query.getModule())) {
            wrapper.like(SysAuditLog::getModule, query.getModule());
        }
        if (StringUtils.hasText(query.getUsername())) {
            wrapper.like(SysAuditLog::getUsername, query.getUsername());
        }
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(SysAuditLog::getOpType, query.getType());
        }
        applyTimeRange(wrapper, query);
        wrapper.orderByDesc(SysAuditLog::getCreateTime);
        return PageResult.of(auditLogMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper));
    }

    @Override
    public PageResult<SysLoginLog> pageLogin(AuditLogQuery query) {
        LambdaQueryWrapper<SysLoginLog> wrapper = Wrappers.<SysLoginLog>lambdaQuery();
        if (StringUtils.hasText(query.getUsername())) {
            wrapper.like(SysLoginLog::getUsername, query.getUsername());
        }
        if (StringUtils.hasText(query.getType())) {
            wrapper.eq(SysLoginLog::getLoginType, query.getType());
        }
        if (StringUtils.hasText(query.getStartTime())) {
            wrapper.ge(SysLoginLog::getLoginTime, LocalDateTime.parse(query.getStartTime(), FORMATTER));
        }
        if (StringUtils.hasText(query.getEndTime())) {
            wrapper.le(SysLoginLog::getLoginTime, LocalDateTime.parse(query.getEndTime(), FORMATTER));
        }
        wrapper.orderByDesc(SysLoginLog::getLoginTime);
        return PageResult.of(loginLogMapper.selectPage(
                new Page<>(query.getPageNum(), query.getPageSize()), wrapper));
    }

    private void applyTimeRange(LambdaQueryWrapper<SysAuditLog> wrapper, AuditLogQuery query) {
        if (StringUtils.hasText(query.getStartTime())) {
            wrapper.ge(SysAuditLog::getCreateTime, LocalDateTime.parse(query.getStartTime(), FORMATTER));
        }
        if (StringUtils.hasText(query.getEndTime())) {
            wrapper.le(SysAuditLog::getCreateTime, LocalDateTime.parse(query.getEndTime(), FORMATTER));
        }
    }

    @Override
    public void record(SysAuditLog log) {
        if (log == null) {
            return;
        }
        if (log.getCreateTime() == null) {
            log.setCreateTime(LocalDateTime.now());
        }
        auditLogMapper.insert(log);
    }
}
