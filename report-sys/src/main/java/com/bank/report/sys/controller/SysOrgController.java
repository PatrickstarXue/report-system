package com.bank.report.sys.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.sys.dto.OrgSaveRequest;
import com.bank.report.sys.dto.OrgTreeNode;
import com.bank.report.sys.service.SysOrgService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 机构管理接口
 */
@RestController
@RequestMapping("/api/system/org")
public class SysOrgController {

    @Autowired
    private SysOrgService orgService;

    /** 机构树是各业务页面通用的基础数据，所有登录用户均可读取（增删改仍需机构管理权限） */
    @GetMapping("/tree")
    public Result<List<OrgTreeNode>> tree() {
        return Result.ok(orgService.tree());
    }

    @PostMapping
    @RequirePermission("system:org:add")
    @AuditLog(module = "机构管理", operation = "新增机构", type = "INSERT", recordParams = true)
    public Result<Void> create(@RequestBody @Validated OrgSaveRequest request) {
        orgService.createOrUpdate(request);
        return Result.ok();
    }

    @PutMapping
    @RequirePermission("system:org:edit")
    @AuditLog(module = "机构管理", operation = "修改机构", type = "UPDATE", recordParams = true)
    public Result<Void> update(@RequestBody @Validated OrgSaveRequest request) {
        orgService.createOrUpdate(request);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission("system:org:delete")
    @AuditLog(module = "机构管理", operation = "删除机构", type = "DELETE")
    public Result<Void> delete(@PathVariable("id") String id) {
        orgService.deleteOrg(id);
        return Result.ok();
    }
}
