package com.bank.report.sys.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.bank.report.common.api.PageResult;
import com.bank.report.sys.dto.PermissionGrantRequest;
import com.bank.report.sys.dto.RoleQuery;
import com.bank.report.sys.dto.RoleSaveRequest;
import com.bank.report.common.api.model.SysRole;

import java.util.List;

/**
 * 角色服务
 */
public interface SysRoleService extends IService<SysRole> {

    PageResult<SysRole> pageRoles(RoleQuery query);

    void createOrUpdate(RoleSaveRequest request);

    void deleteRole(String id);

    /** 授予角色权限（全量覆盖） */
    void grantPermissions(PermissionGrantRequest request);

    List<String> permissionIdsOfRole(String roleId);
}
