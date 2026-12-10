package com.bank.report.system.metadata.controller;

import com.bank.report.common.api.Result;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.system.metadata.dto.FieldExtendRequest;
import com.bank.report.system.metadata.entity.MetaField;
import com.bank.report.system.metadata.entity.MetaModel;
import com.bank.report.system.metadata.mapper.MetaModelMapper;
import com.bank.report.system.metadata.service.MetaFieldAlterService;
import com.bank.report.system.metadata.service.MetaFieldService;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/meta/field")
public class MetaFieldController extends MetaItemController<MetaField, String> {

    @Autowired private MetaFieldService fieldService;
    @Autowired private MetaFieldAlterService alterService;
    @Autowired private MetaModelMapper modelMapper;

    @Override
    protected IService<MetaField> service() { return fieldService; }

    @Override
    protected Class<MetaField> entityClass() { return MetaField.class; }

    /** 新增字段（同步物理表） */
    @PostMapping("/add")
    public Result<Boolean> add(@RequestBody MetaField field) {
        MetaModel model = requireModel(field.getModelId());
        boolean synced = alterService.addField(field, model);
        return Result.ok(synced);
    }

    /** 加长字段：仅允许增大长度（同步物理表） */
    @PostMapping("/extend")
    public Result<Boolean> extend(@RequestBody FieldExtendRequest request) {
        MetaField field = fieldService.getById(request.getId());
        if (field == null) throw new BusinessException(ResultCode.PARAM_ERROR, "字段不存在");
        MetaModel model = requireModel(field.getModelId());
        boolean synced = alterService.extendField(field, model, request.getDataLength());
        return Result.ok(synced);
    }

    /** 字段定义不允许删除 */
    @Override
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        throw new BusinessException(ResultCode.BUSINESS_ERROR, "字段不允许删除，只能加长");
    }

    private MetaModel requireModel(String id) {
        MetaModel model = modelMapper.selectById(id);
        if (model == null) throw new BusinessException(ResultCode.PARAM_ERROR, "报表模型不存在");
        return model;
    }
}
