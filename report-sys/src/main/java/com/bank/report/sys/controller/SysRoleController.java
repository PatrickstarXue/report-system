package com.bank.report.sys.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.sys.dto.PermissionGrantRequest;
import com.bank.report.sys.dto.PermissionTreeNode;
import com.bank.report.sys.dto.RoleQuery;
import com.bank.report.sys.dto.RoleSaveRequest;
import com.bank.report.common.api.model.SysRole;
import com.bank.report.sys.service.SysPermissionService;
import com.bank.report.sys.service.SysRoleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 角色管理接口
 */
@RestController
@RequestMapping("/api/system/role")
public class SysRoleController {

    @Autowired
    private SysRoleService roleService;

    @Autowired
    private SysPermissionService permissionService;

    /** 角色授权用的权限树（原独立「菜单权限」页面已并入角色管理） */
    @GetMapping("/permission-tree")
    @RequirePermission("system:role:list")
    public Result<List<PermissionTreeNode>> permissionTree() {
        return Result.ok(permissionService.tree());
    }

    @GetMapping("/page")
    @RequirePermission("system:role:list")
    public Result<PageResult<SysRole>> page(@ModelAttribute RoleQuery query) {
        return Result.ok(roleService.pageRoles(query));
    }

    @PostMapping
    @RequirePermission("system:role:add")
    @AuditLog(module = "角色管理", operation = "新增角色", type = "INSERT", recordParams = true)
    public Result<Void> create(@RequestBody @Validated RoleSaveRequest request) {
        roleService.createOrUpdate(request);
        return Result.ok();
    }

    @PutMapping
    @RequirePermission("system:role:edit")
    @AuditLog(module = "角色管理", operation = "修改角色", type = "UPDATE", recordParams = true)
    public Result<Void> update(@RequestBody @Validated RoleSaveRequest request) {
        roleService.createOrUpdate(request);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("system:role:delete")
    @AuditLog(module = "角色管理", operation = "删除角色", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        roleService.deleteRole(id);
        return Result.ok();
    }

    @GetMapping("/{id}/permissions")
    @RequirePermission("system:role:list")
    public Result<List<String>> permissionIds(@PathVariable("id") String id) {
        return Result.ok(roleService.permissionIdsOfRole(id));
    }

    @PutMapping("/permissions")
    @RequirePermission("system:role:grant")
    @AuditLog(module = "角色管理", operation = "授予权限", type = "UPDATE")
    public Result<Void> grantPermissions(@RequestBody @Validated PermissionGrantRequest request) {
        roleService.grantPermissions(request);
        return Result.ok();
    }
}
