package com.bank.report.system.report.service.impl;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.system.metadata.util.TableNaming;
import com.bank.report.system.report.service.ReportLoadService;
import com.bank.report.system.report.util.ReportPeriod;
import com.bank.report.system.report.util.ReportTableUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * GBase 业务库跑批与数据加工：
 * 1) 跑批数据落 LOAD 表（_L，LOAD_DT 为普通 DATE 字段）
 * 2) 调用数据加工存储过程 PROC_xxx(p_load_dt)：内部写死样例数据，按 LOAD_DT 先删后插产出 REPORT 表数据
 * 3) 过程产出后同步覆盖 LOAD 表，使 _L 始终等于跑批完成时的初始数据；界面操作只改 _R
 * 4) 旧批次装载路径额外用普通 SQL 把 BATCH_ID 挂到当前批次
 */
@Service
public class ReportLoadServiceImpl implements ReportLoadService {

    private static final Logger log = LoggerFactory.getLogger(ReportLoadServiceImpl.class);
    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Set<String> SYSTEM_COLS = new HashSet<>(Arrays.asList(
            "ID", "BATCH_ID", "LOAD_DT", "DELETED", "CREATE_BY", "CREATE_TIME", "UPDATE_BY", "UPDATE_TIME"));

    @Autowired
    @Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private com.bank.report.system.metadata.service.MetaProcService procService;

    @Override
    public int loadPeriod(String batchId, String modelId, String period, int rows) {
        requireGbaseModel(modelId);
        String dataDate = periodToDate(period);
        List<MetaLookupApi.FieldBrief> fields = dataFields(modelId);
        List<String> dataCols = dataColumns(fields);
        if (dataCols.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "数据模型未配置可装载的业务字段");
        }
        if (rows < 1 || rows > 1000) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "生成行数需在 1 到 1000 之间");
        }
        List<Map<String, Object>> dataRows = new ArrayList<>();
        for (int i = 1; i <= rows; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (String col : dataCols) row.put(col, simulateValue(findField(fields, col), i));
            dataRows.add(row);
        }
        return importRows(batchId, modelId, period, dataRows);
    }

    @Override
    public int importRows(String batchId, String modelId, String period, List<Map<String, Object>> rows) {
        MetaLookupApi.ModelBrief model = requireGbaseModel(modelId);
        String dataDate = periodToDate(period);
        String loadTable = safe(TableNaming.loadTable(model.getTableName()));
        List<MetaLookupApi.FieldBrief> fields = dataFields(modelId);
        List<String> dataCols = dataColumns(fields);
        if (dataCols.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "数据模型未配置可装载的业务字段");
        }

        // 1) 清空 LOAD 表当期数据（跑批重跑幂等）
        gbaseJdbcTemplate.update("DELETE FROM " + loadTable + " WHERE LOAD_DT = ?", java.sql.Date.valueOf(dataDate));

        // 2) 写入跑批明细到 LOAD 表（仅业务字段，白名单校验）
        List<String> cols = new ArrayList<>();
        cols.add("ID"); cols.add("LOAD_DT"); cols.add("BATCH_ID"); cols.addAll(dataCols);
        cols.add("DELETED"); cols.add("CREATE_BY"); cols.add("CREATE_TIME");
        String insertSql = "INSERT INTO " + loadTable + " (" + String.join(",", cols) + ") VALUES ("
                + placeholders(cols.size()) + ")";
        LoginUser user = UserContext.get();
        String operatorId = user == null ? "SYSTEM" : user.getUserId();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                List<Object> args = new ArrayList<>();
                args.add(UUID.randomUUID().toString().replace("-", ""));
                args.add(java.sql.Date.valueOf(dataDate));
                args.add(batchId);
                for (String col : dataCols) {
                    Object v = row == null ? null : firstValue(row, col);
                    args.add(normalizeValue(v, findField(fields, col)));
                }
                args.add(0);
                args.add(operatorId);
                args.add(LocalDateTime.now());
                gbaseJdbcTemplate.update(insertSql, args.toArray());
            }
        }

        // 3) 调用数据加工过程产出 REPORT 表当期数据 + 挂到当前批次
        return callProcedure(batchId, modelId, dataDate);
    }

    @Override
    public int callProcedure(String batchId, String modelId, String dataDate) {
        int loaded = callProcedure(modelId, dataDate);
        // LOAD→REPORT 挂批次：过程写死的数据 BATCH_ID 为空，用普通 SQL 刷成本批次
        if (batchId != null && !batchId.trim().isEmpty()) {
            MetaLookupApi.ModelBrief model = requireGbaseModel(modelId);
            String reportTable = safe(TableNaming.reportTable(model.getTableName()));
            gbaseJdbcTemplate.update("UPDATE " + reportTable + " SET BATCH_ID = ? WHERE LOAD_DT = ? AND (BATCH_ID IS NULL OR BATCH_ID = '')",
                    batchId, java.sql.Date.valueOf(dataDate));
        }
        return loaded;
    }

    @Override
    public int callProcedure(String modelId, String dataDate) {
        MetaLookupApi.ModelBrief model = requireGbaseModel(modelId);
        if (dataDate == null || !DATE_PATTERN.matcher(dataDate).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法的装载数据日期: " + dataDate + "（应为 yyyy-MM-dd）");
        }
        // 优先调用加工配置中为当前报表维护的存储过程；未配置则回退命名约定 PROC_<简称>_<表>
        String proc = safe(procService.resolveProcName(modelId));
        String reportTable = safe(TableNaming.reportTable(model.getTableName()));
        // GBase 9.5 必须用原生 CALL，不能用 JDBC {call ?} 转义语法
        gbaseJdbcTemplate.execute("CALL " + proc + "('" + dataDate + "')");
        Long count = gbaseJdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + reportTable + " WHERE LOAD_DT = ? AND DELETED = 0", Long.class,
                java.sql.Date.valueOf(dataDate));
        int loaded = count == null ? 0 : count.intValue();
        log.info("GBase 数据加工完成 model={} dataDate={} rows={} report={}",
                model.getModelCode(), dataDate, loaded, reportTable);
        // 跑批完成态快照到 _L：后续任何页面操作只改 _R，重新生成时此处再次覆盖
        snapshotInitial(model, dataDate);
        return loaded;
    }

    /** 用存储过程产出的数据覆盖 LOAD 表，保证 _L = 未经人工修改的初始数据 */
    private void snapshotInitial(MetaLookupApi.ModelBrief model, String dataDate) {
        String loadTable = safe(TableNaming.loadTable(model.getTableName()));
        String reportTable = safe(TableNaming.reportTable(model.getTableName()));
        List<String> cols = ReportTableUtil.columns(gbaseJdbcTemplate, loadTable);
        String colList = String.join(",", cols);
        java.sql.Date date = java.sql.Date.valueOf(dataDate);
        gbaseJdbcTemplate.update("DELETE FROM " + loadTable + " WHERE LOAD_DT = ?", date);
        gbaseJdbcTemplate.update("INSERT INTO " + loadTable + " (" + colList + ") SELECT " + colList
                + " FROM " + reportTable + " WHERE LOAD_DT = ? AND DELETED = 0", date);
        log.info("初始数据快照完成 model={} dataDate={} load={}", model.getModelCode(), dataDate, loadTable);
    }

    /** 期次 → 数据日期：统一委托 ReportPeriod，避免多处口径不一致 */
    private String periodToDate(String period) {
        return ReportPeriod.toDataDate(period);
    }

    private MetaLookupApi.ModelBrief requireGbaseModel(String modelId) {
        MetaLookupApi.ModelBrief model = metaLookupApi.model(modelId);
        if (model == null || model.getTableName() == null || model.getTableName().trim().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "模型不存在或未配置表名");
        }
        if (!"GBASE".equalsIgnoreCase(model.getDataLayer())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "该模型不是 GBase 业务库模型，无需加工");
        }
        return model;
    }

    private List<MetaLookupApi.FieldBrief> dataFields(String modelId) {
        return metaLookupApi.fieldsOfModel(modelId);
    }

    private List<String> dataColumns(List<MetaLookupApi.FieldBrief> fields) {
        List<String> cols = new ArrayList<>();
        if (fields != null) {
            for (MetaLookupApi.FieldBrief f : fields) {
                String code = f.getFieldCode();
                if (hasText(code) && !SYSTEM_COLS.contains(code.toUpperCase())
                        && SAFE_IDENT.matcher(code).matches()) {
                    cols.add(code.toUpperCase());
                }
            }
        }
        return cols;
    }

    private Object firstValue(Map<String, Object> row, String col) {
        if (row.containsKey(col)) return row.get(col);
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (col.equalsIgnoreCase(e.getKey())) return e.getValue();
        }
        return null;
    }

    private Object normalizeValue(Object v, MetaLookupApi.FieldBrief field) {
        if (v == null || field == null || field.getDataType() == null) return v;
        String type = field.getDataType().toUpperCase();
        if (("INTEGER".equals(type) || "BIGINT".equals(type) || "DECIMAL".equals(type)) && v instanceof String) {
            try { return new java.math.BigDecimal((String) v); } catch (Exception ignore) { return v; }
        }
        return v;
    }

    private MetaLookupApi.FieldBrief findField(List<MetaLookupApi.FieldBrief> fields, String code) {
        if (fields == null) return null;
        for (MetaLookupApi.FieldBrief f : fields) {
            if (code.equalsIgnoreCase(f.getFieldCode())) return f;
        }
        return null;
    }

    private Object simulateValue(MetaLookupApi.FieldBrief field, int seq) {
        String defaultVal = field == null ? null : field.getDefaultValue();
        if (hasText(defaultVal)) return defaultVal.replace("{seq}", String.valueOf(seq));
        String type = field == null || field.getDataType() == null ? "VARCHAR" : field.getDataType().toUpperCase();
        if ("INTEGER".equals(type) || "BIGINT".equals(type) || "DECIMAL".equals(type)) return seq;
        if ("DATE".equals(type)) return LocalDate.now().toString();
        if ("TIMESTAMP".equals(type)) return LocalDateTime.now().withNano(0).toString();
        String code = field == null ? "FIELD" : field.getFieldCode();
        String value = "LOAD_" + code + "_" + seq;
        int len = field == null || field.getDataLength() == null || field.getDataLength() <= 0
                ? 64 : field.getDataLength();
        return value.length() > len ? value.substring(0, len) : value;
    }

    private String placeholders(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(",");
            sb.append("?");
        }
        return sb.toString();
    }

    private String safe(String name) {
        if (name == null || !SAFE_IDENT.matcher(name).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法标识符: " + name);
        }
        return name;
    }

    private boolean hasText(String s) {
        return s != null && s.trim().length() > 0;
    }
}
