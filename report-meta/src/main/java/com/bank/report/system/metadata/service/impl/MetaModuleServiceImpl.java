package com.bank.report.system.metadata.service.impl;

import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.api.auth.SysLookupApi;
import com.bank.report.system.metadata.dto.ModuleConfigVO;
import com.bank.report.system.metadata.dto.TableGenerateRequest;
import com.bank.report.system.metadata.entity.*;
import com.bank.report.system.metadata.mapper.*;
import com.bank.report.system.metadata.service.MetaModuleService;
import com.bank.report.system.portal.entity.ModuleFunc;
import com.bank.report.system.portal.entity.PortalFunc;
import com.bank.report.system.portal.mapper.ModuleFuncMapper;
import com.bank.report.system.portal.mapper.PortalFuncMapper;
import com.bank.report.system.metadata.util.TableNaming;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class MetaModuleServiceImpl extends ServiceImpl<MetaModuleMapper, MetaModule> implements MetaModuleService {

    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    /** 报送模块菜单的父节点（系统初始化脚本中 menu:module 的 ID） */
    private static final String MODULE_MENU_PARENT_ID = "40";
    private static final String SUPER_ADMIN_ROLE_ID = "1";

    private final MetaModelMapper modelMapper;
    private final MetaFieldMapper fieldMapper;
    private final MetaFormMapper formMapper;
    private final MetaRuleMapper ruleMapper;
    private final MetaTemplateMapper templateMapper;
    private final JdbcTemplate jdbcTemplate;
    @org.springframework.beans.factory.annotation.Qualifier("gbaseJdbcTemplate")
    private final JdbcTemplate gbaseJdbcTemplate;
    private final SysLookupApi sysLookupApi;
    private final PortalFuncMapper portalFuncMapper;
    private final ModuleFuncMapper moduleFuncMapper;

    public MetaModuleServiceImpl(MetaModelMapper modelMapper, MetaFieldMapper fieldMapper,
                                 MetaFormMapper formMapper, MetaRuleMapper ruleMapper,
                                 MetaTemplateMapper templateMapper, JdbcTemplate jdbcTemplate,
                                 @org.springframework.beans.factory.annotation.Qualifier("gbaseJdbcTemplate") JdbcTemplate gbaseJdbcTemplate,
                                 SysLookupApi sysLookupApi,
                                 PortalFuncMapper portalFuncMapper, ModuleFuncMapper moduleFuncMapper) {
        this.modelMapper = modelMapper;
        this.fieldMapper = fieldMapper;
        this.formMapper = formMapper;
        this.ruleMapper = ruleMapper;
        this.templateMapper = templateMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.gbaseJdbcTemplate = gbaseJdbcTemplate;
        this.sysLookupApi = sysLookupApi;
        this.portalFuncMapper = portalFuncMapper;
        this.moduleFuncMapper = moduleFuncMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveModule(MetaModule module) {
        if (!StringUtils.hasText(module.getModuleCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请输入模块编码");
        }
        module.setModuleCode(module.getModuleCode().trim());
        if (module.getStatus() == null) module.setStatus(1);
        if (!StringUtils.hasText(module.getRegulator())) module.setRegulator("SAFE");
        saveOrUpdate(module);
        syncModuleAccess(module);
        MetaLookupApiImpl.invalidateAll();
    }

    /**
     * 确保模块拥有菜单权限与通用功能搭配：
     * 缺少菜单权限时自动建 menu:module:CODE 并授予超级管理员，
     * 缺少功能搭配时默认绑定全部启用的通用功能，否则模块不会出现在左侧菜单与总地图。
     */
    private void syncModuleAccess(MetaModule module) {
        String permCode = "menu:module:" + module.getModuleCode();
        // 权限节点的建/改/授权统一交给系统管理服务（ensurePermission 是幂等 upsert），
        // 避免元数据服务直接操作 sys_permission / sys_role_permission 两张系统表。
        SysLookupApi.PermSpec menuSpec = new SysLookupApi.PermSpec();
        menuSpec.setParentId(MODULE_MENU_PARENT_ID);
        menuSpec.setPermCode(permCode);
        menuSpec.setPermName(module.getModuleName());
        menuSpec.setPermType("MENU");
        menuSpec.setMenuPath("/module/home?moduleId={moduleId}");
        menuSpec.setIcon("grid");
        menuSpec.setSortNo(99);
        menuSpec.setVisibleFlag(1);
        menuSpec.setStatus(module.getStatus() == null ? 1 : module.getStatus());
        String permissionId = sysLookupApi.ensurePermission(menuSpec);

        // 为该模块生成模块级功能权限（func:<CODE>:<FUNC>），作为模块子节点可逐项授权；
        // 超管默认拥有全部功能权限。幂等：已存在则跳过。
        List<PortalFunc> allFuncs = portalFuncMapper.selectList(Wrappers.<PortalFunc>query()
                .eq("STATUS", 1).orderByAsc("SORT_NO"));
        if (allFuncs != null) {
            for (PortalFunc func : allFuncs) {
                SysLookupApi.PermSpec funcSpec = new SysLookupApi.PermSpec();
                funcSpec.setParentId(permissionId);
                funcSpec.setPermCode("func:" + module.getModuleCode() + ":" + func.getFuncCode());
                funcSpec.setPermName(func.getFuncName());
                funcSpec.setPermType("BUTTON");
                funcSpec.setSortNo(func.getSortNo());
                funcSpec.setVisibleFlag(0);
                funcSpec.setStatus(1);
                sysLookupApi.ensurePermission(funcSpec);
            }
        }

        Long bound = moduleFuncMapper.selectCount(Wrappers.<ModuleFunc>query()
                .eq("MODULE_ID", module.getId()));
        if (bound != null && bound > 0) {
            return;
        }
        List<PortalFunc> funcs = portalFuncMapper.selectList(Wrappers.<PortalFunc>query()
                .eq("STATUS", 1).orderByAsc("SORT_NO"));
        for (PortalFunc func : funcs) {
            ModuleFunc binding = new ModuleFunc();
            binding.setModuleId(module.getId());
            binding.setFuncId(func.getId());
            binding.setEnabled(1);
            binding.setSortNo(func.getSortNo());
            moduleFuncMapper.insert(binding);
        }
    }

    @Override
    public ModuleConfigVO config(String moduleId) {
        MetaModule module = getById(moduleId);
        if (module == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "模块不存在: " + moduleId);
        }
        ModuleConfigVO vo = new ModuleConfigVO();
        vo.setModule(module);
        vo.setModels(models(moduleId));
        List<MetaField> allFields = new java.util.ArrayList<>();
        for (MetaModel m : vo.getModels()) {
            allFields.addAll(fields(m.getId()));
        }
        vo.setFields(allFields);
        vo.setForms(forms(moduleId));
        vo.setRules(rules(moduleId));
        vo.setTemplates(templates(moduleId));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publish(String moduleId, boolean publish) {
        MetaModule module = getById(moduleId);
        if (module == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "模块不存在: " + moduleId);
        }
        module.setStatus(publish ? 1 : 0);
        updateById(module);
        syncModuleAccess(module);
        MetaLookupApiImpl.invalidateAll();
    }

    @Override
    public void generateTable(TableGenerateRequest request) {
        String table = request.getTableName();
        if (table == null || !SAFE_IDENT.matcher(table).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法表名: " + table);
        }
        boolean gbase = "GBASE".equalsIgnoreCase(request.getDataLayer());
        if (!gbase && !"DM".equalsIgnoreCase(request.getDataLayer())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的数据层: " + request.getDataLayer());
        }
        if (request.getColumns() == null || request.getColumns().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "字段列表不能为空");
        }
        if (gbase) {
            generateGbaseTables(table, request.getColumns(), request.getSampleRows());
        } else {
            generateDmTable(table, request.getColumns());
        }
    }

    /** 达梦系统库：保持原单表逻辑，IF NOT EXISTS 幂等 */
    private void generateDmTable(String table, List<TableGenerateRequest.ColumnDef> columns) {
        StringBuilder ddl = new StringBuilder("CREATE TABLE IF NOT EXISTS ").append(table).append(" (");
        boolean first = true;
        for (TableGenerateRequest.ColumnDef col : columns) {
            String name = col.getFieldCode();
            if (name == null || !SAFE_IDENT.matcher(name).matches()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "非法字段名: " + name);
            }
            if (!first) ddl.append(", ");
            first = false;
            ddl.append(name).append(' ').append(sqlType(col));
            if (Integer.valueOf(1).equals(col.getNullable())) ddl.append(" NULL");
            else ddl.append(" NOT NULL");
            if (Integer.valueOf(1).equals(col.getPrimaryKey())) ddl.append(" PRIMARY KEY");
        }
        ddl.append(')');
        jdbcTemplate.execute(ddl.toString());
    }

    /**
     * GBase 业务库：每个模型生成两张普通表 + 一个数据加工存储过程。
     * - LOAD 表（_L）：跑批装载的当期原始明细，LOAD_DT 为普通 DATE 字段
     * - REPORT 表（_R）：业务填报/修改 + 加工产出，LOAD_DT 为普通 DATE 列（不做分区）
     * - PROC_xxx(IN p_load_dt DATE)：数据加工——写死样例数据，先按 LOAD_DT 删除当期再插入，幂等覆盖
     * 注意：GBase 8a 普通表无需显式 DISTRIBUTED BY，LOAD_DT 保留为普通字段。
     */
    private void generateGbaseTables(String baseTable, List<TableGenerateRequest.ColumnDef> businessColumns,
                                     List<Map<String, Object>> sampleRows) {
        String reportTable = TableNaming.reportTable(baseTable);
        String loadTable = TableNaming.loadTable(baseTable);
        String procName = TableNaming.processProcedure(baseTable);

        // 业务字段 -> 列定义（保留顺序）
        Map<String, String> cols = new LinkedHashMap<>();
        List<String> pkCols = new ArrayList<>();
        for (TableGenerateRequest.ColumnDef col : businessColumns) {
            String name = col.getFieldCode();
            if (name == null || !SAFE_IDENT.matcher(name).matches()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "非法字段名: " + name);
            }
            cols.put(name.toUpperCase(), gbaseSqlType(col));
            if (Integer.valueOf(1).equals(col.getPrimaryKey())) pkCols.add(name.toUpperCase());
        }
        // 数据日期 LOAD_DT（普通字段，不分区）与系统字段
        cols.put("LOAD_DT", "DATE");
        cols.put("BATCH_ID", "VARCHAR(32)");
        cols.put("DELETED", "INTEGER DEFAULT 0");
        cols.put("CREATE_BY", "VARCHAR(32)");
        cols.put("CREATE_TIME", "DATETIME");
        cols.put("UPDATE_BY", "VARCHAR(32)");
        cols.put("UPDATE_TIME", "DATETIME");
        if (!cols.containsKey("ID")) {
            cols.put("ID", "VARCHAR(32)");
        }
        // 保留 LOAD_DT 与 ID 组成主键，保证同一数据日期幂等覆盖
        if (!pkCols.contains("LOAD_DT")) pkCols.add("LOAD_DT");
        if (!pkCols.contains("ID")) pkCols.add("ID");

        String ddlBody = gbaseTableBody(cols, pkCols);
        gbaseJdbcTemplate.execute("CREATE TABLE IF NOT EXISTS " + loadTable + ddlBody);
        gbaseJdbcTemplate.execute("CREATE TABLE IF NOT EXISTS " + reportTable + ddlBody);

        // 数据加工存储过程：写死样例数据，按 LOAD_DT 先删后插（幂等覆盖），静态 SQL
        String allCols = String.join(",", cols.keySet());
        StringBuilder procSql = new StringBuilder("CREATE PROCEDURE ").append(procName)
                .append("(IN p_load_dt DATE) BEGIN ")
                .append("DELETE FROM ").append(reportTable).append(" WHERE LOAD_DT = p_load_dt; ");
        List<String> valueRows = buildSampleValues(cols.keySet(), businessColumns, sampleRows);
        if (!valueRows.isEmpty()) {
            procSql.append("INSERT INTO ").append(reportTable).append(" (").append(allCols).append(") VALUES ")
                    .append(String.join(",", valueRows)).append("; ");
        }
        procSql.append("END");
        try { gbaseJdbcTemplate.execute("DROP PROCEDURE IF EXISTS " + procName); } catch (Exception ignore) { }
        gbaseJdbcTemplate.execute(procSql.toString());
    }

    /** 生成写死的样例 VALUES 行。LOAD_DT 统一用参数 p_load_dt，ID 用固定样例号，审计列写死。 */
    private List<String> buildSampleValues(Set<String> colNames, List<TableGenerateRequest.ColumnDef> businessColumns,
                                           List<Map<String, Object>> sampleRows) {
        List<String> rows = new ArrayList<>();
        int count = (sampleRows == null || sampleRows.isEmpty()) ? 2 : sampleRows.size();
        for (int i = 0; i < count; i++) {
            Map<String, Object> sample = (sampleRows == null || sampleRows.isEmpty())
                    ? null : sampleRows.get(i);
            List<String> vals = new ArrayList<>();
            int seq = i + 1;
            for (String col : colNames) {
                if ("LOAD_DT".equals(col)) { vals.add("p_load_dt"); continue; }
                if ("DELETED".equals(col)) { vals.add("0"); continue; }
                if ("CREATE_BY".equals(col) || "UPDATE_BY".equals(col)) { vals.add("'SYSTEM'"); continue; }
                if ("CREATE_TIME".equals(col) || "UPDATE_TIME".equals(col)) { vals.add("'2026-01-01 00:00:00'"); continue; }
                if ("BATCH_ID".equals(col)) { vals.add("''"); continue; }
                if ("ID".equals(col)) { vals.add("'SAMPLE" + seq + "'"); continue; }
                Object v = sample == null ? null : sample.get(col);
                if (v == null) {
                    // 兼容大小写 key
                    for (Map.Entry<String, Object> e : sample.entrySet()) {
                        if (e.getKey().equalsIgnoreCase(col)) { v = e.getValue(); break; }
                    }
                }
                if (v == null) v = defaultSampleValue(col, businessColumns);
                vals.add(sqlLiteral(v));
            }
            rows.add("(" + String.join(",", vals) + ")");
        }
        return rows;
    }

    private Object defaultSampleValue(String col, List<TableGenerateRequest.ColumnDef> businessColumns) {
        for (TableGenerateRequest.ColumnDef c : businessColumns) {
            if (c.getFieldCode() != null && c.getFieldCode().equalsIgnoreCase(col)) {
                String type = c.getDataType() == null ? "VARCHAR" : c.getDataType().toUpperCase();
                if ("INTEGER".equals(type) || "BIGINT".equals(type) || "DECIMAL".equals(type)) {
                    return 1;
                }
                if ("DATE".equals(type)) return "2026-01-01";
                if ("TIMESTAMP".equals(type)) return "2026-01-01 00:00:00";
                return col;
            }
        }
        return col;
    }

    /** SQL 字面量：数值不加引号；字符串转义反斜杠、单引号与控制字符（GBase 兼容 MySQL 转义） */
    private String sqlLiteral(Object v) {
        if (v == null) return "NULL";
        String s = String.valueOf(v).trim();
        if (s.matches("-?\\d+(\\.\\d+)?")) return s;
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '\'': sb.append("''"); break;
                case '\0': sb.append("\\0"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\u001a': sb.append("\\Z"); break;
                default: sb.append(c);
            }
        }
        return "'" + sb + "'";
    }

    private String gbaseTableBody(Map<String, String> cols, List<String> pkCols) {
        StringBuilder ddl = new StringBuilder(" (");
        boolean first = true;
        for (Map.Entry<String, String> e : cols.entrySet()) {
            if (!first) ddl.append(", ");
            first = false;
            ddl.append(e.getKey()).append(' ').append(e.getValue());
        }
        if (!pkCols.isEmpty()) ddl.append(", PRIMARY KEY (").append(String.join(",", pkCols)).append(')');
        return ddl.append(')').toString();
    }

    /** GBase 8a 类型映射：CLOB→TEXT，TIMESTAMP→DATETIME（GBase 的 TIMESTAMP 无默认值会报错） */
    private String gbaseSqlType(TableGenerateRequest.ColumnDef col) {
        String type = sqlType(col);
        if ("CLOB".equals(type)) return "TEXT";
        if ("TIMESTAMP".equals(type)) return "DATETIME";
        return type;
    }

    private String sqlType(TableGenerateRequest.ColumnDef col) {
        String type = col.getDataType() == null ? "VARCHAR" : col.getDataType().toUpperCase();
        if (!type.matches("VARCHAR|CHAR|INTEGER|BIGINT|DECIMAL|TIMESTAMP|DATE|TEXT|CLOB")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的字段类型: " + type);
        }
        Integer len = col.getDataLength();
        if ("DECIMAL".equals(type)) {
            int precision = (len == null || len <= 0) ? 18 : len;
            int scale = (col.getDecimalScale() == null || col.getDecimalScale() < 0) ? 2 : col.getDecimalScale();
            if (scale > precision) scale = precision;
            return "DECIMAL(" + precision + "," + scale + ")";
        }
        if (("VARCHAR".equals(type) || "CHAR".equals(type)) && len != null && len > 0) {
            return type + "(" + len + ")";
        }
        return type;
    }

    @Override
    public List<MetaModel> models(String moduleId) {
        return modelMapper.selectList(Wrappers.<MetaModel>lambdaQuery()
                .eq(MetaModel::getModuleId, moduleId)
                .orderByAsc(MetaModel::getSortNo, MetaModel::getCreateTime));
    }

    @Override
    public List<MetaField> fields(String modelId) {
        return fieldMapper.selectList(Wrappers.<MetaField>lambdaQuery()
                .eq(MetaField::getModelId, modelId)
                .orderByAsc(MetaField::getSortNo));
    }

    @Override
    public List<MetaForm> forms(String moduleId) {
        return formMapper.selectList(Wrappers.<MetaForm>lambdaQuery()
                .eq(MetaForm::getModuleId, moduleId)
                .orderByAsc(MetaForm::getSortNo));
    }

    @Override
    public List<MetaRule> rules(String moduleId) {
        return ruleMapper.selectList(Wrappers.<MetaRule>lambdaQuery()
                .eq(MetaRule::getModuleId, moduleId)
                .orderByAsc(MetaRule::getPriority));
    }

    @Override
    public List<MetaTemplate> templates(String moduleId) {
        return templateMapper.selectList(Wrappers.<MetaTemplate>lambdaQuery()
                .eq(MetaTemplate::getModuleId, moduleId)
                .orderByDesc(MetaTemplate::getCreateTime));
    }
}
