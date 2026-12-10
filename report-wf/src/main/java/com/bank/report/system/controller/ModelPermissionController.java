package com.bank.report.system.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.system.dto.ModelPermissionGrantRequest;
import com.bank.report.system.dto.ModelPermissionVO;
import com.bank.report.system.service.ModelPermissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 表级权限接口（角色授权弹窗使用）
 */
@RestController
@RequestMapping("/api/system/model-permission")
public class ModelPermissionController {

    @Autowired private ModelPermissionService service;

    @GetMapping("/role/{roleId}")
    @RequirePermission("system:role:list")
    public Result<List<ModelPermissionVO>> listOfRole(@PathVariable("roleId") String roleId) {
        return Result.ok(service.listOfRole(roleId));
    }

    @PutMapping("/role")
    @RequirePermission("system:role:grant")
    @AuditLog(module = "角色管理", operation = "授予表级权限", type = "UPDATE")
    public Result<Void> grant(@RequestBody @Validated ModelPermissionGrantRequest request) {
        service.grant(request);
        return Result.ok();
    }
}
