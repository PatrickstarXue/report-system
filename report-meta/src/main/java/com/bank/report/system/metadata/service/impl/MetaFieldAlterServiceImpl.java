package com.bank.report.system.metadata.service.impl;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bank.report.system.metadata.entity.MetaField;
import com.bank.report.system.metadata.entity.MetaModel;
import com.bank.report.system.metadata.mapper.MetaFieldMapper;
import com.bank.report.system.metadata.mapper.MetaModelMapper;
import com.bank.report.system.metadata.service.MetaFieldAlterService;
import com.bank.report.system.metadata.util.TableNaming;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class MetaFieldAlterServiceImpl implements MetaFieldAlterService {

    private static final Logger log = LoggerFactory.getLogger(MetaFieldAlterServiceImpl.class);
    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    private static final Set<String> SYSTEM_COLS = new HashSet<>(Arrays.asList(
            "ID", "BATCH_ID", "LOAD_DT", "DELETED", "CREATE_BY", "CREATE_TIME", "UPDATE_BY", "UPDATE_TIME"));
    private static final Set<String> ALLOWED_TYPES = new HashSet<>(Arrays.asList(
            "VARCHAR", "CHAR", "INTEGER", "BIGINT", "DECIMAL", "TIMESTAMP", "DATE", "TEXT", "CLOB"));

    @Autowired private MetaFieldMapper fieldMapper;
    @Autowired private MetaModelMapper modelMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired @Qualifier("gbaseJdbcTemplate") private JdbcTemplate gbaseJdbcTemplate;

    @Override
    public boolean addField(MetaField field, MetaModel model) {
        String code = validate(field);
        if (SYSTEM_COLS.contains(code)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "系统字段不能新增: " + code);
        }
        Long exists = fieldMapper.selectCount(new QueryWrapper<MetaField>()
                .eq("MODEL_ID", model.getId()).eq("FIELD_CODE", code));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字段已存在: " + code);
        }
        field.setModelId(model.getId());
        field.setFieldCode(code);
        if (field.getStatus() == null) field.setStatus(1);
        if (field.getDeleted() == null) field.setDeleted(0);
        fieldMapper.insert(field);
        MetaLookupApiImpl.invalidateAll();

        String ddlType = sqlType(field);
        boolean synced = true;
        if ("GBASE".equalsIgnoreCase(model.getDataLayer())) {
            synced = alterGbase(model, "ADD (" + code + " " + ddlType + ")");
        } else {
            alterDm(model, "ADD COLUMN " + code + " " + ddlType);
        }
        return synced;
    }

    @Override
    public boolean extendField(MetaField field, MetaModel model, int newLength) {
        String code = validate(field);
        MetaField current = fieldMapper.selectById(field.getId());
        if (current == null) throw new BusinessException(ResultCode.PARAM_ERROR, "字段不存在");
        if (!code.equalsIgnoreCase(current.getFieldCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不允许修改字段编码");
        }
        int old = current.getDataLength() == null ? 0 : current.getDataLength();
        if (newLength < old) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字段长度只能增大，不能缩小");
        }
        if (newLength > 4000) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字段长度不能超过 4000");
        }
        if (newLength == old) return true;
        current.setDataLength(newLength);
        fieldMapper.updateById(current);
        MetaLookupApiImpl.invalidateAll();
        String ddlType = sqlType(current);
        boolean synced = true;
        if ("GBASE".equalsIgnoreCase(model.getDataLayer())) {
            synced = alterGbase(model, "MODIFY (" + code + " " + ddlType + ")");
        } else {
            alterDm(model, "MODIFY COLUMN " + code + " " + ddlType);
        }
        return synced;
    }

    private String validate(MetaField field) {
        if (field == null || !StringUtils.hasText(field.getFieldCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字段编码不能为空");
        }
        String code = field.getFieldCode().trim().toUpperCase();
        if (!SAFE_IDENT.matcher(code).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字段编码不合法: " + code);
        }
        String type = field.getDataType() == null ? "VARCHAR" : field.getDataType().trim().toUpperCase();
        if (!ALLOWED_TYPES.contains(type)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的字段类型: " + type);
        }
        field.setDataType(type);
        field.setFieldCode(code);
        return code;
    }

    private String sqlType(MetaField f) {
        String type = f.getDataType();
        Integer len = f.getDataLength();
        if ("DECIMAL".equals(type)) {
            int precision = (len == null || len <= 0) ? 18 : len;
            int scale = (f.getDataPrecision() == null || f.getDataPrecision() < 0) ? 2 : f.getDataPrecision();
            if (scale > precision) scale = precision;
            return "DECIMAL(" + precision + "," + scale + ")";
        }
        if (("VARCHAR".equals(type) || "CHAR".equals(type)) && len != null && len > 0) {
            return type + "(" + len + ")";
        }
        return type;
    }

    private boolean alterGbase(MetaModel model, String alter) {
        List<String> tables = Arrays.asList(TableNaming.reportTable(model.getTableName()),
                TableNaming.loadTable(model.getTableName()));
        boolean synced = true;
        for (String table : tables) {
            try {
                gbaseJdbcTemplate.execute("ALTER TABLE " + safe(table) + " " + alter);
            } catch (Exception e) {
                synced = false;
                log.warn("GBase 字段变更失败 table={} alter={} error={}", table, alter, e.getMessage());
            }
        }
        return synced;
    }

    private void alterDm(MetaModel model, String alter) {
        jdbcTemplate.execute("ALTER TABLE " + safe(model.getTableName()) + " " + alter);
    }

    private String safe(String name) {
        if (name == null || !SAFE_IDENT.matcher(name).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法表名: " + name);
        }
        return name;
    }
}
