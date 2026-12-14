package com.bank.report.system.metadata.controller;

import com.bank.report.common.api.Result;
import com.bank.report.system.metadata.dto.ModelCreateRequest;
import com.bank.report.system.metadata.dto.TableGenerateRequest;
import com.bank.report.system.metadata.entity.MetaModel;
import com.bank.report.system.metadata.service.MetaModelService;
import com.bank.report.system.metadata.service.MetaModuleService;
import com.bank.report.system.metadata.service.impl.MetaLookupApiImpl;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RestController
@RequestMapping("/api/meta/model")
public class MetaModelController extends MetaItemController<MetaModel, String> {

    @Autowired
    private MetaModelService modelService;
    @Autowired
    private MetaModuleService moduleService;

    @Override
    protected IService<MetaModel> service() {
        return modelService;
    }

    @Override
    protected Class<MetaModel> entityClass() {
        return MetaModel.class;
    }

    /** 新增报表模型：校验唯一性 → 建立空的 _R/_L 物理表 → 写模型元数据 */
    @PostMapping("/create")
    public Result<Void> create(@RequestBody ModelCreateRequest request) {
        MetaModel model = request.getModel();
        if (model == null) {
            return Result.fail(400, "模型信息不能为空");
        }
        if (model.getTableName() == null || !model.getTableName().trim().matches("^[A-Za-z][A-Za-z0-9_]{0,62}$")) {
            return Result.fail(400, "表名不合法（仅字母开头，字母数字下划线）");
        }
        model.setTableName(model.getTableName().trim().toUpperCase());
        Long exists = modelService.count(new QueryWrapper<MetaModel>()
                .eq("MODULE_ID", model.getModuleId()).eq("MODEL_CODE", model.getModelCode()));
        if (exists != null && exists > 0) {
            return Result.fail(400, "该模块下模型编码已存在");
        }
        if (model.getStatus() == null) model.setStatus(1);
        if (!"DM".equalsIgnoreCase(model.getDataLayer())) model.setDataLayer("GBASE");

        // 建空表：仅 ID 主键 + 系统字段，业务字段后续在"字段定义"逐个追加
        if ("GBASE".equalsIgnoreCase(model.getDataLayer())) {
            TableGenerateRequest gen = new TableGenerateRequest();
            gen.setTableName(model.getTableName());
            gen.setDataLayer("GBASE");
            gen.setShortName(request.getShortName());
            TableGenerateRequest.ColumnDef idCol = new TableGenerateRequest.ColumnDef();
            idCol.setFieldCode("ID");
            idCol.setDataType("VARCHAR");
            idCol.setDataLength(32);
            idCol.setNullable(0);
            idCol.setPrimaryKey(1);
            gen.setColumns(Collections.singletonList(idCol));
            if (Boolean.FALSE.equals(request.getInitProcedure())) {
                gen.setSampleRows(Collections.emptyList());
            }
            moduleService.generateTable(gen);
        } else {
            TableGenerateRequest gen = new TableGenerateRequest();
            gen.setTableName(model.getTableName());
            gen.setDataLayer("DM");
            TableGenerateRequest.ColumnDef idCol = new TableGenerateRequest.ColumnDef();
            idCol.setFieldCode("ID");
            idCol.setDataType("VARCHAR");
            idCol.setDataLength(32);
            idCol.setPrimaryKey(1);
            idCol.setNullable(0);
            gen.setColumns(Collections.singletonList(idCol));
            moduleService.generateTable(gen);
        }
        modelService.save(model);
        MetaLookupApiImpl.invalidateAll();
        return Result.ok();
    }
}
