package com.bank.report.sys.controller;

import com.bank.report.common.annotation.AuditLog;
import com.bank.report.common.annotation.RequirePermission;
import com.bank.report.common.api.Result;
import com.bank.report.sys.entity.SysDictItem;
import com.bank.report.sys.entity.SysDictType;
import com.bank.report.sys.service.SysDictService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 数据字典接口
 */
@RestController
@RequestMapping("/api/system/dict")
public class SysDictController {

    @Autowired
    private SysDictService dictService;

    @GetMapping("/types")
    public Result<List<SysDictType>> types() {
        return Result.ok(dictService.types());
    }

    @GetMapping("/items")
    public Result<List<SysDictItem>> items(@RequestParam("dictCode") String dictCode) {
        return Result.ok(dictService.items(dictCode));
    }

    @PostMapping("/type")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "保存字典类型", type = "UPDATE")
    public Result<Void> saveType(@RequestBody SysDictType type) {
        dictService.saveType(type);
        return Result.ok();
    }

    @PostMapping("/item")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "保存字典项", type = "UPDATE")
    public Result<Void> saveItem(@RequestBody SysDictItem item) {
        dictService.saveItem(item);
        return Result.ok();
    }

    @DeleteMapping("/type/{id}")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "删除字典类型", type = "DELETE")
    public Result<Void> deleteType(@PathVariable("id") String id) {
        dictService.deleteType(id);
        return Result.ok();
    }

    @DeleteMapping("/item/{id}")
    @RequirePermission("system:dict:edit")
    @AuditLog(module = "数据字典", operation = "删除字典项", type = "DELETE")
    public Result<Void> deleteItem(@PathVariable("id") String id) {
        dictService.deleteItem(id);
        return Result.ok();
    }
}
