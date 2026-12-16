package com.bank.report.sys.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.Result;
import com.bank.report.sys.dto.RoleAssignRequest;
import com.bank.report.sys.dto.UserQuery;
import com.bank.report.sys.dto.UserSaveRequest;
import com.bank.report.sys.dto.UserVO;
import com.bank.report.sys.service.SysUserService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户管理接口
 */
@RestController
@RequestMapping("/api/system/user")
public class SysUserController {

    @Autowired
    private SysUserService userService;

    @GetMapping("/page")
    @RequirePermission("system:user:list")
    public Result<PageResult<UserVO>> page(@ModelAttribute UserQuery query) {
        return Result.ok(userService.pageUsers(query));
    }

    @GetMapping("/locked-ids")
    @RequirePermission("system:user:list")
    public Result<List<String>> lockedIds() {
        return Result.ok(userService.lockedUserIds());
    }

    @GetMapping("/{id}")
    @RequirePermission("system:user:list")
    public Result<UserVO> detail(@PathVariable("id") String id) {
        return Result.ok(userService.detail(id));
    }

    @PostMapping
    @RequirePermission("system:user:add")
    @AuditLog(module = "用户管理", operation = "新增用户", type = "INSERT", recordParams = true)
    public Result<Void> create(@RequestBody @Validated UserSaveRequest request) {
        userService.createOrUpdate(request);
        return Result.ok();
    }

    @PutMapping
    @RequirePermission("system:user:edit")
    @AuditLog(module = "用户管理", operation = "修改用户", type = "UPDATE", recordParams = true)
    public Result<Void> update(@RequestBody @Validated UserSaveRequest request) {
        userService.createOrUpdate(request);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @RequirePermission("system:user:edit")
    @AuditLog(module = "用户管理", operation = "启停用户", type = "UPDATE", recordParams = true)
    public Result<Void> updateStatus(@PathVariable("id") String id, @RequestParam("status") Integer status) {
        userService.updateStatus(id, status);
        return Result.ok();
    }

    @PostMapping("/{id}/init-password")
    @RequirePermission("system:user:edit")
    @AuditLog(module = "用户管理", operation = "初始化密码", type = "UPDATE")
    public Result<Void> initPassword(@PathVariable("id") String id) {
        userService.initPassword(id);
        return Result.ok();
    }

    @PostMapping("/{id}/unlock")
    @RequirePermission("system:user:edit")
    @AuditLog(module = "用户管理", operation = "解锁账号", type = "UPDATE")
    public Result<Void> unlock(@PathVariable("id") String id) {
        userService.unlock(id);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("system:user:delete")
    @AuditLog(module = "用户管理", operation = "删除用户", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        userService.deleteUser(id);
        return Result.ok();
    }

    @PutMapping("/roles")
    @RequirePermission("system:user:assign")
    @AuditLog(module = "用户管理", operation = "分配角色", type = "UPDATE")
    public Result<Void> assignRoles(@RequestBody @Validated RoleAssignRequest request) {
        userService.assignRoles(request);
        return Result.ok();
    }

    @GetMapping("/{id}/roles")
    @RequirePermission("system:user:list")
    public Result<List<String>> roleIds(@PathVariable("id") String id) {
        return Result.ok(userService.roleIdsOfUser(id));
    }

    @GetMapping("/{id}/permissions")
    @RequirePermission("system:user:list")
    public Result<List<String>> permissions(@PathVariable("id") String id) {
        return Result.ok(userService.permissionCodesOfUser(id));
    }
}
