package com.bank.report.sys.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.bank.report.sys.dto.PermissionTreeNode;
import com.bank.report.common.api.model.SysPermission;

import java.util.List;

/**
 * 权限服务
 */
public interface SysPermissionService extends IService<SysPermission> {

    /** 全部权限树（供角色授权使用） */
    List<PermissionTreeNode> tree();
}
