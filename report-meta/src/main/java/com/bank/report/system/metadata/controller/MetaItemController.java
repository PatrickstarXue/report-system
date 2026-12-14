package com.bank.report.system.metadata.controller;

import com.bank.report.common.api.Result;
import com.bank.report.system.metadata.service.impl.MetaLookupApiImpl;
import com.baomidou.mybatisplus.extension.service.IService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.lang.reflect.Field;
import java.io.Serializable;
import java.util.List;

/**
 * 元数据子项通用控制器基类
 * @param <T> 实体类型
 */
public abstract class MetaItemController<T, ID extends Serializable> {

    protected abstract IService<T> service();

    protected abstract Class<T> entityClass();

    /** 按父级外键查询（字段名由子类指定，null 表示全量） */
    @GetMapping("/list")
    public Result<List<T>> list(@RequestParam(required = false) String parentField,
                                @RequestParam(required = false) String parentValue) {
        if (parentField == null || parentValue == null) {
            return Result.ok(service().list());
        }
        // 白名单：仅允许实体中声明的字段，避免任意字段注入
        Field field = findField(parentField);
        if (field == null) {
            return Result.ok(java.util.Collections.emptyList());
        }
        String column = snake(parentField);
        return Result.ok(service().list(new QueryWrapper<T>().eq(column, parentValue)));
    }

    @GetMapping("/{id}")
    public Result<T> get(@PathVariable("id") ID id) {
        return Result.ok(service().getById(id));
    }

    @PostMapping
    public Result<Void> save(@RequestBody T entity) {
        service().saveOrUpdate(entity);
        MetaLookupApiImpl.invalidateAll();
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") ID id) {
        service().removeById(id);
        MetaLookupApiImpl.invalidateAll();
        return Result.ok();
    }

    private Field findField(String name) {
        for (Field f : entityClass().getDeclaredFields()) {
            if (f.getName().equals(name)) return f;
        }
        return null;
    }

    private String snake(String name) {
        StringBuilder sb = new StringBuilder();
        for (char c : name.toCharArray()) {
            if (Character.isUpperCase(c)) sb.append('_').append(Character.toLowerCase(c));
            else sb.append(c);
        }
        return sb.toString();
    }
}
