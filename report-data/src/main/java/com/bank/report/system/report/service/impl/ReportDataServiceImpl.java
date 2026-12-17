package com.bank.report.system.report.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.api.meta.MetaLookupApi;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.common.api.ResultCode;
import com.bank.report.common.security.LoginUser;
import com.bank.report.common.security.UserContext;
import com.bank.report.system.metadata.util.TableNaming;
import com.bank.report.common.api.auth.ModelPermissionChecker;
import com.bank.report.system.report.dto.DataQuery;
import com.bank.report.system.report.dto.DataSaveRequest;
import com.bank.report.system.report.dto.ExportFile;
import com.bank.report.system.report.dto.InitialCompareVO;
import com.bank.report.system.report.dto.InitialQuery;
import com.bank.report.system.report.dto.RecordCountCompareQuery;
import com.bank.report.system.report.dto.RecordCountCompareVO;
import com.bank.report.system.report.dto.ReportFilter;
import com.bank.report.system.report.dto.ReportQuery;
import com.bank.report.system.report.dto.ReportTodoQuery;
import com.bank.report.system.report.dto.ReportTodoViewVO;
import com.bank.report.system.report.dto.TodoAddRequest;
import com.bank.report.system.report.dto.TodoDeleteRequest;
import com.bank.report.system.report.dto.TodoSaveRequest;
import com.bank.report.system.report.entity.SysReportGeneration;
import com.bank.report.system.report.mapper.SysReportGenerationMapper;
import com.bank.report.system.report.util.ReportPeriod;
import com.bank.report.system.report.util.ReportTableUtil;
import com.bank.report.system.report.util.XlsxWriter;
import com.bank.report.system.workflow.entity.WfInstance;
import com.bank.report.system.workflow.entity.WfTask;
import com.bank.report.system.workflow.mapper.WfInstanceMapper;
import com.bank.report.system.workflow.mapper.WfTaskMapper;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.dao.DataAccessException;
import com.bank.report.system.report.entity.DataChange;
import com.bank.report.system.report.mapper.DataChangeMapper;
import com.bank.report.system.report.service.ReportDataService;
import com.bank.report.system.validation.dto.RealtimeRequest;
import com.bank.report.system.validation.service.ValidationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

import static com.bank.report.system.report.service.ReportBatchService.STATUS_DRAFT;

@Service
public class ReportDataServiceImpl implements ReportDataService {

    private static final Logger log = LoggerFactory.getLogger(ReportDataServiceImpl.class);

    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");
    private static final DateTimeFormatter TIMESTAMP_SECOND_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String ZIP_TYPE = "application/zip";
    private static final Set<String> SYSTEM_COLUMNS = new HashSet<>(Arrays.asList(
            "ID", "BATCH_ID", "DELETED", "CREATE_BY", "CREATE_TIME", "UPDATE_BY", "UPDATE_TIME"));

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;
    @Autowired private MetaLookupApi metaLookupApi;
    @Autowired private DataChangeMapper dataChangeMapper;
    @Autowired private ValidationService validationService;
    @Autowired private ModelPermissionChecker modelPermissionService;
    @Autowired private WfTaskMapper taskMapper;
    @Autowired private WfInstanceMapper instanceMapper;
    @Autowired private SysReportGenerationMapper generationMapper;

    @Override
    public PageResult<Map<String, Object>> page(DataQuery query) {
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_QUERY)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的查询权限，请联系管理员授权");
        }
        String table = physicalTable(model);
        JdbcTemplate jdbc = jdbcOf(model);
        ensureSystemColumns(model);

        StringBuilder where = new StringBuilder(" BATCH_ID = ? AND DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        args.add(query.getBatchId());
        if (query.getConditions() != null) {
            for (Map.Entry<String, Object> e : query.getConditions().entrySet()) {
                String col = safeColumn(e.getKey());
                where.append(" AND ").append(col).append(" = ? ");
                args.add(e.getValue());
            }
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where, Long.class, args.toArray());
        int offset = (query.getPageNum() - 1) * query.getPageSize();
        String sql = "SELECT * FROM " + table + " WHERE " + where + " LIMIT " + query.getPageSize() + " OFFSET " + offset;
        List<Map<String, Object>> rows = jdbc.query(sql, rs -> {
            List<Map<String, Object>> list = new ArrayList<>();
            ResultSetMetaData md = rs.getMetaData();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= md.getColumnCount(); i++) {
                    row.put(md.getColumnLabel(i).toUpperCase(), rs.getObject(i));
                }
                list.add(row);
            }
            return list;
        }, args.toArray());
        return new PageResult<>(rows, total == null ? 0 : total, query.getPageSize(), query.getPageNum());
    }

    @Override
    public Map<String, Object> detail(String batchId, String modelId, String dataId) {
        MetaLookupApi.ModelBrief model = requireModel(modelId);
        String table = physicalTable(model);
        List<Map<String, Object>> rows = jdbcOf(model).query(
                "SELECT * FROM " + table + " WHERE BATCH_ID = ? AND ID = ? AND DELETED = 0", rs -> {
                    List<Map<String, Object>> list = new ArrayList<>();
                    ResultSetMetaData md = rs.getMetaData();
                    if (rs.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= md.getColumnCount(); i++) row.put(md.getColumnLabel(i).toUpperCase(), rs.getObject(i));
                        list.add(row);
                    }
                    return list;
                }, batchId, dataId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public String save(DataSaveRequest request) {
        MetaLookupApi.ModelBrief model = requireModel(request.getModelId());
        if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_FILL)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的填报权限，请联系管理员授权");
        }
        String table = physicalTable(model);
        JdbcTemplate jdbc = jdbcOf(model);
        ensureSystemColumns(model);
        checkBatchEditable(request.getBatchId());

        LoginUser user = currentUser();
        Set<String> allowed = allowedColumns(request.getModelId());
        Map<String, Object> data = new LinkedHashMap<>();
        if (request.getData() != null) {
            for (Map.Entry<String, Object> e : request.getData().entrySet()) {
                String col = safeColumn(e.getKey());
                if (col.equals("ID") || col.equals("BATCH_ID") || col.equals("DELETED")) continue;
                if (!allowed.contains(col)) throw new BusinessException(ResultCode.PARAM_ERROR, "非法字段: " + e.getKey());
                data.put(col, e.getValue());
            }
        }
        if (data.isEmpty()) throw new BusinessException(ResultCode.PARAM_ERROR, "没有可保存的字段");
        normalizeDateValues(request.getModelId(), data);

        String dataId = request.getDataId();
        if (dataId == null || dataId.isEmpty()) {
            dataId = UUID.randomUUID().toString().replace("-", "");
            List<String> cols = new ArrayList<>(data.keySet());
            cols.add(0, "ID"); cols.add(1, "BATCH_ID");
            cols.add("CREATE_BY"); cols.add("CREATE_TIME");
            StringBuilder ph = new StringBuilder();
            for (int i = 0; i < cols.size(); i++) { if (i > 0) ph.append(","); ph.append("?"); }
            List<Object> args = new ArrayList<>();
            args.add(dataId); args.add(request.getBatchId());
            for (String c : data.keySet()) args.add(data.get(c));
            args.add(user.getUserId()); args.add(LocalDateTime.now());
            jdbc.update("INSERT INTO " + table + " (" + String.join(",", cols) + ") VALUES (" + ph + ")", args.toArray());
            recordChange(request.getBatchId(), request.getModelId(), dataId, "INSERT", null, data, user);
            runRealtimeValidation(request.getBatchId(), request.getModelId(), dataId);
        } else {
            Map<String, Object> before = detail(request.getBatchId(), request.getModelId(), dataId);
            StringBuilder set = new StringBuilder();
            List<Object> args = new ArrayList<>();
            for (Map.Entry<String, Object> e : data.entrySet()) {
                if (set.length() > 0) set.append(",");
                set.append(e.getKey()).append("=?");
                args.add(e.getValue());
            }
            set.append(",UPDATE_BY=?,UPDATE_TIME=?");
            args.add(user.getUserId()); args.add(LocalDateTime.now());
            args.add(request.getBatchId()); args.add(dataId);
            jdbc.update("UPDATE " + table + " SET " + set + " WHERE BATCH_ID=? AND ID=? AND DELETED=0", args.toArray());
            recordChange(request.getBatchId(), request.getModelId(), dataId, "UPDATE", before, data, user);
            runRealtimeValidation(request.getBatchId(), request.getModelId(), dataId);
        }
        return dataId;
    }

    @Override
    public void delete(String batchId, String modelId, String dataId) {
        MetaLookupApi.ModelBrief model = requireModel(modelId);
        if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_FILL)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的填报权限，请联系管理员授权");
        }
        String table = physicalTable(model);
        checkBatchEditable(batchId);
        Map<String, Object> before = detail(batchId, modelId, dataId);
        LoginUser user = currentUser();
        jdbcOf(model).update("UPDATE " + table + " SET DELETED=1, UPDATE_BY=?, UPDATE_TIME=? WHERE BATCH_ID=? AND ID=? AND DELETED=0",
                user.getUserId(), LocalDateTime.now(), batchId, dataId);
        recordChange(batchId, modelId, dataId, "DELETE", before, null, user);
    }

    @Override
    public void ensureSystemColumns(String modelId) {
        ensureSystemColumns(requireModel(modelId));
    }

    /** GBase 双表在建表时已带齐系统列；DM 单表仍按旧逻辑动态补列，兼容历史表 */
    private void ensureSystemColumns(MetaLookupApi.ModelBrief model) {
        if (isGbase(model)) return;
        String table = physicalTable(model);
        Set<String> existing = new HashSet<>();
        jdbcTemplate.query("SELECT COLUMN_NAME FROM USER_TAB_COLUMNS WHERE TABLE_NAME=?", rs -> {
            while (rs.next()) existing.add(rs.getString(1).toUpperCase());
        }, table);
        Map<String, String> missing = new LinkedHashMap<>();
        if (!existing.contains("BATCH_ID")) missing.put("BATCH_ID", "VARCHAR(32)");
        if (!existing.contains("DELETED")) missing.put("DELETED", "INTEGER DEFAULT 0");
        if (!existing.contains("CREATE_BY")) missing.put("CREATE_BY", "VARCHAR(32)");
        if (!existing.contains("CREATE_TIME")) missing.put("CREATE_TIME", "TIMESTAMP");
        if (!existing.contains("UPDATE_BY")) missing.put("UPDATE_BY", "VARCHAR(32)");
        if (!existing.contains("UPDATE_TIME")) missing.put("UPDATE_TIME", "TIMESTAMP");
        for (Map.Entry<String, String> e : missing.entrySet()) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD " + e.getKey() + " " + e.getValue());
        }
    }

    @Override
    public ReportTodoViewVO todoView(ReportTodoQuery query) {
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        LoginUser user = currentUser();
        if (!canViewTodoReport(model, query.getInstanceId(), user)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "您没有查看该报表数据的权限");
        }
        String normalized = ReportPeriod.normalizePeriod(query.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        ReportTodoViewVO vo = ReportTodoViewVO.of(model.getId(), model.getModelName(), normalized, dataDate);
        vo.setCanEdit(user.isSuperAdmin()
                || modelPermissionService.has(user.getUserId(), model.getId(), ModelPermissionChecker.ACTION_FILL));

        // 表头：模型业务字段（按排序），保证空数据时也能看到应有列
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.enabledFieldsOfModel(model.getId());
        Set<String> fieldCodes = new LinkedHashSet<>();
        List<String> textCodes = new ArrayList<>();
        for (MetaLookupApi.FieldBrief field : fields) {
            if (field.getFieldCode() == null) continue;
            String code = field.getFieldCode().toUpperCase();
            fieldCodes.add(code);
            vo.getColumns().add(new ReportTodoViewVO.Column(code, field.getFieldName(), field.getDataType()));
            if (isTextType(field.getDataType())) textCodes.add(code);
        }

        String table = physicalTable(model);
        JdbcTemplate jdbc = jdbcOf(model);

        // 筛选条件：兼容旧的单列/关键字，并追加多字段条件（AND）
        StringBuilder where = new StringBuilder(" LOAD_DT = ? AND DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        args.add(dataDate);
        appendKeywordWhere(where, args, query.getColumn(), query.getKeyword(), fieldCodes, textCodes, vo);
        appendFilters(where, args, query.getFilters(), fieldCodes, vo);

        try {
            Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where,
                    Long.class, args.toArray());
            vo.setTotal(total == null ? 0L : total);

            int pageSize = query.getPageSize() == null || query.getPageSize() <= 0 ? 20 : Math.min(query.getPageSize(), 500);
            int pageNum = query.getPageNum() == null || query.getPageNum() <= 0 ? 1 : query.getPageNum();
            int offset = (pageNum - 1) * pageSize;
            List<Object> pageArgs = new ArrayList<>(args);
            String sql = "SELECT * FROM " + table + " WHERE " + where
                    + " ORDER BY 1 LIMIT " + pageSize + " OFFSET " + offset;
            List<Map<String, Object>> rows = jdbc.query(sql, rs -> {
                List<Map<String, Object>> list = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    try {
                        Object id = rs.getObject("ID");
                        if (id != null) row.put("_ROW_ID", String.valueOf(id));
                    } catch (Exception ignore) { /* 无 ID 列的兼容表 */ }
                    for (String code : fieldCodes) {
                        Object value;
                        try {
                            value = rs.getObject(code);
                        } catch (Exception ignore) {
                            value = null;
                        }
                        row.put(code, value);
                    }
                    list.add(row);
                }
                return list;
            }, pageArgs.toArray());
            vo.setRows(rows);
        } catch (DataAccessException e) {
            // 业务库不可达时优雅降级，不阻断待办页面
            log.warn("待办查看报表数据失败（业务库不可达）：model={}, period={}, err={}",
                    query.getModelId(), normalized, e.getMessage());
            vo.setOffline(true);
            vo.setTotal(0L);
            vo.setMessage("业务库（GBase）未连通，暂时无法查看报表数据，请联系管理员检查数据源。");
        }
        return vo;
    }

    @Override
    public int todoSave(TodoSaveRequest request) {
        if (request == null || !org.springframework.util.StringUtils.hasText(request.getModelId())
                || !org.springframework.util.StringUtils.hasText(request.getPeriod())
                || request.getRows() == null || request.getRows().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "保存参数不完整");
        }
        LoginUser user = currentUser();
        MetaLookupApi.ModelBrief model = requireModel(request.getModelId());
        if (!user.isSuperAdmin()
                && !modelPermissionService.has(user.getUserId(), model.getId(), ModelPermissionChecker.ACTION_FILL)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的填报权限，无法修改报表数据");
        }
        String normalized = ReportPeriod.normalizePeriod(request.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        String table = physicalTable(model);
        JdbcTemplate jdbc = jdbcOf(model);
        Set<String> allowed = allowedColumns(model.getId());
        int saved = 0;
        for (Map<String, Object> row : request.getRows()) {
            Object idObj = row == null ? null : row.get("_ROW_ID");
            if (idObj == null || !org.springframework.util.StringUtils.hasText(String.valueOf(idObj))) continue;
            String id = safeColumnValue(String.valueOf(idObj));
            normalizeDateValues(model.getId(), row);
            StringBuilder set = new StringBuilder();
            List<Object> args = new ArrayList<>();
            for (Map.Entry<String, Object> e : row.entrySet()) {
                String key = e.getKey();
                if ("_ROW_ID".equals(key) || SYSTEM_COLUMNS.contains(key.toUpperCase())) continue;
                String col = safeColumn(key);
                if (!allowed.contains(col)) throw new BusinessException(ResultCode.PARAM_ERROR, "非法字段: " + key);
                if (set.length() > 0) set.append(",");
                set.append(col).append("=?");
                args.add(e.getValue());
            }
            if (set.length() == 0) continue;
            set.append(",UPDATE_BY=?,UPDATE_TIME=?");
            args.add(user.getUserId());
            args.add(LocalDateTime.now());
            args.add(dataDate);
            args.add(id);
            int n = jdbc.update("UPDATE " + table + " SET " + set + " WHERE LOAD_DT=? AND ID=? AND DELETED=0",
                    args.toArray());
            saved += n;
        }
        if (saved > 0) resetValidationStatus(model, normalized);
        return saved;
    }

    @Override
    public int todoAdd(TodoAddRequest request) {
        if (request == null || !org.springframework.util.StringUtils.hasText(request.getModelId())
                || !org.springframework.util.StringUtils.hasText(request.getPeriod())
                || request.getRow() == null || request.getRow().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "新增参数不完整");
        }
        LoginUser user = currentUser();
        MetaLookupApi.ModelBrief model = requireModel(request.getModelId());
        if (!user.isSuperAdmin()
                && !modelPermissionService.has(user.getUserId(), model.getId(), ModelPermissionChecker.ACTION_FILL)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的填报权限，无法新增报表数据");
        }
        String normalized = ReportPeriod.normalizePeriod(request.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        String table = physicalTable(model);
        JdbcTemplate jdbc = jdbcOf(model);
        Set<String> allowed = allowedColumns(model.getId());

        Map<String, Object> data = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : request.getRow().entrySet()) {
            String key = e.getKey();
            if (key == null || "_ROW_ID".equals(key)) continue;
            String col = safeColumn(key);
            if ("LOAD_DT".equals(col) || SYSTEM_COLUMNS.contains(col)) continue;
            if (!allowed.contains(col)) throw new BusinessException(ResultCode.PARAM_ERROR, "非法字段: " + key);
            data.put(col, e.getValue());
        }
        if (data.isEmpty()) throw new BusinessException(ResultCode.PARAM_ERROR, "请至少填写一个业务字段");
        normalizeDateValues(model.getId(), data);

        String id = UUID.randomUUID().toString().replace("-", "");
        List<String> cols = new ArrayList<>(Arrays.asList(
                "ID", "LOAD_DT", "BATCH_ID", "DELETED", "CREATE_BY", "CREATE_TIME", "UPDATE_BY", "UPDATE_TIME"));
        cols.addAll(data.keySet());
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < cols.size(); i++) {
            if (i > 0) placeholders.append(",");
            placeholders.append("?");
        }
        List<Object> args = new ArrayList<>();
        args.add(id);
        args.add(dataDate);
        args.add("");
        args.add(0);
        args.add(user.getUserId());
        args.add(LocalDateTime.now());
        args.add(user.getUserId());
        args.add(LocalDateTime.now());
        for (Object value : data.values()) args.add(value);

        jdbc.update("INSERT INTO " + table + " (" + String.join(",", cols) + ") VALUES ("
                + placeholders + ")", args.toArray());
        resetValidationStatus(model, normalized);
        return 1;
    }

    @Override
    public int todoDelete(TodoDeleteRequest request) {
        if (request == null || !org.springframework.util.StringUtils.hasText(request.getModelId())
                || !org.springframework.util.StringUtils.hasText(request.getPeriod())
                || !org.springframework.util.StringUtils.hasText(request.getRowId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "删除参数不完整");
        }
        LoginUser user = currentUser();
        MetaLookupApi.ModelBrief model = requireModel(request.getModelId());
        if (!user.isSuperAdmin()
                && !modelPermissionService.has(user.getUserId(), model.getId(), ModelPermissionChecker.ACTION_FILL)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的填报权限，无法删除报表数据");
        }
        String normalized = ReportPeriod.normalizePeriod(request.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        String table = physicalTable(model);
        String id = safeColumnValue(request.getRowId());
        int n = jdbcOf(model).update("UPDATE " + table
                        + " SET DELETED=1, UPDATE_BY=?, UPDATE_TIME=? WHERE LOAD_DT=? AND ID=? AND DELETED=0",
                user.getUserId(), LocalDateTime.now(), dataDate, id);
        if (n > 0) resetValidationStatus(model, normalized);
        return n;
    }

    /** 数据变更后将该表该期的校验状态重置为未校验 */
    private void resetValidationStatus(MetaLookupApi.ModelBrief model, String period) {
        SysReportGeneration gen = generationMapper.selectOne(new QueryWrapper<SysReportGeneration>()
                .eq("MODEL_ID", model.getId()).eq("PERIOD", period).eq("DELETED", 0).last("LIMIT 1"));
        if (gen != null) {
            gen.setValidationStatus("NOT_CHECKED");
            generationMapper.updateById(gen);
        }
    }

    /** 行 ID 仅允许安全字符，防止 SQL 注入 */
    private String safeColumnValue(String value) {
        String v = value.trim();
        if (!v.matches("^[A-Za-z0-9_-]{1,64}$")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "非法的行标识: " + value);
        }
        return v;
    }

    @Override
    public ReportTodoViewVO query(ReportQuery query) {
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        LoginUser user = currentUser();
        if (user == null || (!user.isSuperAdmin()
                && !modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_QUERY))) {
            throw new BusinessException(ResultCode.FORBIDDEN, "您没有该报表的数据查询权限");
        }
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.enabledFieldsOfModel(model.getId());
        ReportTodoViewVO vo = ReportTodoViewVO.of(model.getId(), model.getModelName(), "", "");
        Set<String> fieldCodes = new LinkedHashSet<>();
        List<String> textCodes = new ArrayList<>();
        String orgField = null;
        for (MetaLookupApi.FieldBrief field : fields) {
            if (field.getFieldCode() == null) continue;
            String code = field.getFieldCode().toUpperCase();
            fieldCodes.add(code);
            vo.getColumns().add(new ReportTodoViewVO.Column(code, field.getFieldName(), field.getDataType()));
            if (isTextType(field.getDataType())) textCodes.add(code);
            if (orgField == null && code.matches(".*(ORG|BRANCH|INSTITUTION|BANK_NO|BANK_CODE).*")) orgField = code;
        }

        StringBuilder where = new StringBuilder(" DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        String start = periodToDate(query.getPeriodStart(), false);
        String end = periodToDate(query.getPeriodEnd(), true);
        if (start != null) { where.append(" AND LOAD_DT >= ? "); args.add(start); }
        if (end != null) { where.append(" AND LOAD_DT <= ? "); args.add(end); }
        String orgName = trimToNull(query.getOrgName());
        if (orgField != null && orgName != null) {
            where.append(" AND ").append(orgField).append(" LIKE ? ");
            args.add("%" + orgName + "%");
        }
        appendKeywordWhere(where, args, query.getColumn(), query.getKeyword(), fieldCodes, textCodes, vo);
        appendFilters(where, args, query.getFilters(), fieldCodes, vo);
        String table = physicalTable(model);
        JdbcTemplate jdbc = jdbcOf(model);
        try {
            Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where,
                    Long.class, args.toArray());
            vo.setTotal(total == null ? 0L : total);
            int pageSize = query.getPageSize() == null || query.getPageSize() <= 0 ? 20 : Math.min(query.getPageSize(), 500);
            int pageNum = query.getPageNum() == null || query.getPageNum() <= 0 ? 1 : query.getPageNum();
            List<Object> pageArgs = new ArrayList<>(args);
            // 列头排序：字段白名单校验，方向仅允许 ASC / DESC，无效则回退默认顺序
            String orderBy = "1";
            String orderField = trimToNull(query.getOrderField());
            if (orderField != null) {
                String orderCol = orderField.toUpperCase(Locale.ROOT);
                if (fieldCodes.contains(orderCol) && SAFE_IDENT.matcher(orderCol).matches()) {
                    String dir = "DESC".equalsIgnoreCase(trimToNull(query.getOrderDir())) ? "DESC" : "ASC";
                    orderBy = orderCol + " " + dir + ", 1";
                }
            }
            String sql = "SELECT * FROM " + table + " WHERE " + where + " ORDER BY " + orderBy + " LIMIT " + pageSize
                    + " OFFSET " + (pageNum - 1) * pageSize;
            vo.setRows(jdbc.query(sql, rs -> {
                List<Map<String, Object>> list = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (String code : fieldCodes) {
                        try { row.put(code, rs.getObject(code)); }
                        catch (Exception ignore) { row.put(code, null); }
                    }
                    list.add(row);
                }
                return list;
            }, pageArgs.toArray()));
        } catch (DataAccessException e) {
            log.warn("报表查询失败（业务库不可达）：model={}, err={}", query.getModelId(), e.getMessage());
            vo.setOffline(true);
            vo.setTotal(0L);
            vo.setMessage("业务库（GBase）未连通，暂时无法查询报表数据。");
        }
        return vo;
    }

    @Override
    public RecordCountCompareVO countCompare(RecordCountCompareQuery query) {
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        LoginUser user = currentUser();
        if (user == null || (!user.isSuperAdmin()
                && !modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_QUERY))) {
            throw new BusinessException(ResultCode.FORBIDDEN, "您没有该报表的数据查询权限");
        }
        String pa = trimToNull(query.getPeriodA());
        String pb = trimToNull(query.getPeriodB());
        if (pa == null || pb == null) throw new BusinessException(ResultCode.PARAM_ERROR, "请选择两个期次");
        String dateA = ReportPeriod.toDataDate(pa);
        String dateB = ReportPeriod.toDataDate(pb);
        RecordCountCompareVO vo = new RecordCountCompareVO();
        vo.setModelCode(model.getModelCode());
        vo.setModelName(model.getModelName());
        vo.setTableName(physicalTable(model));
        vo.setPeriodA(ReportPeriod.normalizePeriod(pa));
        vo.setPeriodB(ReportPeriod.normalizePeriod(pb));
        JdbcTemplate jdbc = jdbcOf(model);
        try {
            vo.setCountA(countByPeriod(jdbc, vo.getTableName(), dateA));
            vo.setCountB(countByPeriod(jdbc, vo.getTableName(), dateB));
            vo.setDiff(vo.getCountB() - vo.getCountA());
            vo.setRate(vo.getCountA() == 0
                    ? (vo.getCountB() == 0 ? "0.00%" : "新增")
                    : String.format(Locale.ROOT, "%+.2f%%", vo.getDiff() * 100.0 / vo.getCountA()));
        } catch (DataAccessException e) {
            log.warn("记录数比对失败（业务库不可达）：model={}, err={}", query.getModelId(), e.getMessage());
            vo.setOffline(true);
            vo.setMessage("业务库（GBase）未连通，暂时无法比对记录数。");
        }
        return vo;
    }

    private long countByPeriod(JdbcTemplate jdbc, String table, String dataDate) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE LOAD_DT = ? AND DELETED = 0", Long.class, dataDate);
        return n == null ? 0L : n;
    }

    @Override
    public ReportTodoViewVO initialView(InitialQuery query) {
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        requireGbase(model);
        if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_QUERY)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的查询权限，请联系管理员授权");
        }
        String normalized = ReportPeriod.normalizePeriod(query.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        ReportTodoViewVO vo = ReportTodoViewVO.of(model.getId(), model.getModelName(), normalized, dataDate);

        List<MetaLookupApi.FieldBrief> fields = enabledFields(model.getId());
        Set<String> fieldCodes = new LinkedHashSet<>();
        List<String> textCodes = new ArrayList<>();
        for (MetaLookupApi.FieldBrief field : fields) {
            String code = field.getFieldCode().toUpperCase();
            fieldCodes.add(code);
            vo.getColumns().add(new ReportTodoViewVO.Column(code, field.getFieldName(), field.getDataType()));
            if (isTextType(field.getDataType())) textCodes.add(code);
        }

        StringBuilder where = new StringBuilder(" LOAD_DT = ? AND DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        args.add(dataDate);
        String orgField = findOrgField(fields);
        String orgName = trimToNull(query.getOrgName());
        if (orgField != null && orgName != null) {
            where.append(" AND ").append(orgField).append(" LIKE ? ");
            args.add("%" + orgName + "%");
        }
        appendKeywordWhere(where, args, query.getColumn(), query.getKeyword(), fieldCodes, textCodes, vo);
        appendFilters(where, args, query.getFilters(), fieldCodes, vo);

        String table = TableNaming.loadTable(model.getTableName());
        try {
            Long total = gbaseJdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where,
                    Long.class, args.toArray());
            vo.setTotal(total == null ? 0L : total);
            int pageSize = query.getPageSize() == null || query.getPageSize() <= 0 ? 20 : Math.min(query.getPageSize(), 500);
            int pageNum = query.getPageNum() == null || query.getPageNum() <= 0 ? 1 : query.getPageNum();
            String sql = "SELECT * FROM " + table + " WHERE " + where + " ORDER BY 1 LIMIT " + pageSize
                    + " OFFSET " + (pageNum - 1) * pageSize;
            vo.setRows(gbaseJdbcTemplate.query(sql, rs -> {
                List<Map<String, Object>> list = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("_ROW_ID", String.valueOf(rs.getObject("ID")));
                    for (String code : fieldCodes) row.put(code, rs.getObject(code));
                    list.add(row);
                }
                return list;
            }, args.toArray()));
        } catch (DataAccessException e) {
            log.warn("初始数据查询失败（业务库不可达）：model={}, period={}, err={}",
                    model.getModelCode(), normalized, e.getMessage());
            vo.setOffline(true);
            vo.setTotal(0L);
            vo.setMessage("业务库（GBase）未连通，暂时无法查看初始数据");
        }
        return vo;
    }

    @Override
    public InitialCompareVO initialCompare(InitialQuery query) {
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        requireGbase(model);
        if (!modelPermissionService.hasCurrent(model.getId(), ModelPermissionChecker.ACTION_QUERY)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的查询权限，请联系管理员授权");
        }
        String normalized = ReportPeriod.normalizePeriod(query.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        InitialCompareVO vo = new InitialCompareVO();
        vo.setModelId(model.getId());
        vo.setModelName(model.getModelName());
        vo.setPeriod(normalized);

        List<MetaLookupApi.FieldBrief> fields = enabledFields(model.getId());
        List<String> codes = new ArrayList<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (MetaLookupApi.FieldBrief f : fields) {
            String code = f.getFieldCode().toUpperCase();
            codes.add(code);
            names.put(code, f.getFieldName() == null ? code : f.getFieldName());
        }
        String orgField = findOrgField(fields);
        String orgName = trimToNull(query.getOrgName());
        String initialTable = TableNaming.loadTable(model.getTableName());
        String reportTable = TableNaming.reportTable(model.getTableName());

        try {
            List<Map<String, Object>> initial = readRows(initialTable, dataDate, orgField, orgName, codes);
            List<Map<String, Object>> report = readRows(reportTable, dataDate, orgField, orgName, codes);
            vo.setInitialCount(initial.size());
            vo.setReportCount(report.size());

            Map<String, Integer> initialById = new LinkedHashMap<>();
            for (int i = 0; i < initial.size(); i++) {
                String id = text(initial.get(i).get("_ROW_ID"));
                if (!id.isEmpty()) initialById.putIfAbsent(id, i);
            }
            Set<Integer> matchedInitial = new HashSet<>();
            Set<Integer> matchedReport = new HashSet<>();
            List<int[]> pairs = new ArrayList<>();
            for (int j = 0; j < report.size(); j++) {
                Integer i = initialById.get(text(report.get(j).get("_ROW_ID")));
                if (i != null && !matchedInitial.contains(i)) {
                    pairs.add(new int[]{i, j});
                    matchedInitial.add(i);
                    matchedReport.add(j);
                }
            }
            // 过程产出与跑批明细的行 ID 可能不同，按业务字段重合度再做一次配对
            for (int j = 0; j < report.size(); j++) {
                if (matchedReport.contains(j)) continue;
                int best = -1, bestScore = 0;
                for (int i = 0; i < initial.size(); i++) {
                    if (matchedInitial.contains(i)) continue;
                    int score = 0;
                    for (String code : codes) {
                        String a = text(initial.get(i).get(code));
                        if (!a.isEmpty() && a.equals(text(report.get(j).get(code)))) score++;
                    }
                    if (score > bestScore) { bestScore = score; best = i; }
                }
                if (best >= 0 && bestScore >= 1) {
                    pairs.add(new int[]{best, j});
                    matchedInitial.add(best);
                    matchedReport.add(j);
                }
            }

            for (int[] pair : pairs) {
                Map<String, Object> before = initial.get(pair[0]);
                Map<String, Object> after = report.get(pair[1]);
                List<InitialCompareVO.FieldDiff> diffs = new ArrayList<>();
                for (String code : codes) {
                    if (!text(before.get(code)).equals(text(after.get(code)))) {
                        InitialCompareVO.FieldDiff d = new InitialCompareVO.FieldDiff();
                        d.setCode(code);
                        d.setName(names.get(code));
                        d.setInitialValue(before.get(code));
                        d.setReportValue(after.get(code));
                        diffs.add(d);
                    }
                }
                if (!diffs.isEmpty()) {
                    InitialCompareVO.DiffRow row = new InitialCompareVO.DiffRow();
                    row.setType("MODIFIED");
                    row.setLabel(rowLabel(before, codes));
                    row.setFields(diffs);
                    vo.getRows().add(row);
                }
            }
            for (int i = 0; i < initial.size(); i++) {
                if (matchedInitial.contains(i)) continue;
                InitialCompareVO.DiffRow row = new InitialCompareVO.DiffRow();
                row.setType("DELETED");
                row.setLabel(rowLabel(initial.get(i), codes));
                vo.getRows().add(row);
            }
            for (int j = 0; j < report.size(); j++) {
                if (matchedReport.contains(j)) continue;
                InitialCompareVO.DiffRow row = new InitialCompareVO.DiffRow();
                row.setType("ADDED");
                row.setLabel(rowLabel(report.get(j), codes));
                vo.getRows().add(row);
            }
        } catch (DataAccessException e) {
            log.warn("初始数据对比失败（业务库不可达）：model={}, period={}, err={}",
                    model.getModelCode(), normalized, e.getMessage());
            vo.setOffline(true);
            vo.setMessage("业务库（GBase）未连通，暂时无法对比数据");
        }
        return vo;
    }

    @Override
    public int initialReset(InitialQuery query) {
        LoginUser user = currentUser();
        MetaLookupApi.ModelBrief model = requireModel(query.getModelId());
        requireGbase(model);
        if (!user.isSuperAdmin()
                && !modelPermissionService.has(user.getUserId(), model.getId(), ModelPermissionChecker.ACTION_FILL)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "您没有「" + model.getModelName() + "」的填报权限，无法初始化报表数据");
        }
        String normalized = ReportPeriod.normalizePeriod(query.getPeriod());
        String dataDate = ReportPeriod.toDataDate(normalized);
        String loadTable = TableNaming.loadTable(model.getTableName());
        String reportTable = TableNaming.reportTable(model.getTableName());
        java.sql.Date date = java.sql.Date.valueOf(dataDate);
        try {
            Long initialCount = gbaseJdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + loadTable + " WHERE LOAD_DT = ? AND DELETED = 0", Long.class, date);
            if (initialCount == null || initialCount == 0) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR, "当期无初始数据，无法初始化");
            }
            List<String> cols = ReportTableUtil.columns(gbaseJdbcTemplate, loadTable);
            String colList = String.join(",", cols);
            gbaseJdbcTemplate.update("DELETE FROM " + reportTable + " WHERE LOAD_DT = ?", date);
            int restored = gbaseJdbcTemplate.update("INSERT INTO " + reportTable + " (" + colList + ") SELECT "
                    + colList + " FROM " + loadTable + " WHERE LOAD_DT = ? AND DELETED = 0", date);
            resetValidationStatus(model, normalized);
            log.info("报表数据已恢复至跑批完成态 model={} period={} rows={}", model.getModelCode(), normalized, restored);
            return restored;
        } catch (DataAccessException e) {
            log.error("初始化失败（业务库不可达）：model={} period={} err={}",
                    model.getModelCode(), normalized, e.getMessage());
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "业务库（GBase）未连通，暂时无法初始化");
        }
    }

    private void requireGbase(MetaLookupApi.ModelBrief model) {
        if (!isGbase(model)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "该模型不是 GBase 业务库模型，无初始数据");
        }
    }

    private List<MetaLookupApi.FieldBrief> enabledFields(String modelId) {
        return metaLookupApi.enabledFieldsOfModel(modelId);
    }

    private String findOrgField(List<MetaLookupApi.FieldBrief> fields) {
        for (MetaLookupApi.FieldBrief f : fields) {
            String code = f.getFieldCode() == null ? "" : f.getFieldCode().toUpperCase();
            if (code.matches(".*(ORG|BRANCH|INSTITUTION|BANK_NO|BANK_CODE).*")) return code;
        }
        return null;
    }

    private void appendKeywordWhere(StringBuilder where, List<Object> args, String column, String keyword,
                                    Set<String> fieldCodes, List<String> textCodes, ReportTodoViewVO vo) {
        String kw = trimToNull(keyword);
        String col = trimToNull(column);
        if (col != null) col = col.toUpperCase();
        if (col != null && fieldCodes.contains(col)) {
            if (isTextType(columnType(vo, col))) {
                where.append(" AND ").append(col).append(" LIKE ? ");
                args.add("%" + (kw == null ? "" : kw) + "%");
            } else if (kw != null) {
                where.append(" AND CAST(").append(col).append(" AS VARCHAR(200)) LIKE ? ");
                args.add("%" + kw + "%");
            }
        } else if (kw != null && !textCodes.isEmpty()) {
            where.append(" AND (");
            for (int i = 0; i < textCodes.size(); i++) {
                if (i > 0) where.append(" OR ");
                where.append(textCodes.get(i)).append(" LIKE ?");
                args.add("%" + kw + "%");
            }
            where.append(") ");
        }
    }

    /** 多字段筛选：字段名白名单 + 操作符白名单 + 参数绑定，条件之间 AND */
    private void appendFilters(StringBuilder where, List<Object> args, List<ReportFilter> filters,
                               Set<String> fieldCodes, ReportTodoViewVO vo) {
        if (filters == null || filters.isEmpty()) return;
        for (ReportFilter filter : filters) {
            if (filter == null || !org.springframework.util.StringUtils.hasText(filter.getField())) continue;
            String col = filter.getField().trim().toUpperCase();
            // 双重校验：字段必须属于当前模型启用字段，且仅含安全标识符字符
            if (!fieldCodes.contains(col) || !SAFE_IDENT.matcher(col).matches()) continue;
            String op = filter.getOp() == null ? "CONTAINS" : filter.getOp().trim().toUpperCase();
            String val = trimToNull(filter.getValue());
            boolean noValue = "EMPTY".equals(op) || "NEMPTY".equals(op);
            if (!noValue && val == null) continue;
            boolean text = isTextType(columnType(vo, col));
            if ("CONTAINS".equals(op)) {
                if (text) {
                    where.append(" AND ").append(col).append(" LIKE ? ");
                } else {
                    where.append(" AND CAST(").append(col).append(" AS VARCHAR(200)) LIKE ? ");
                }
                args.add("%" + val + "%");
            } else if ("EMPTY".equals(op)) {
                where.append(" AND (").append(col).append(" IS NULL OR CAST(")
                        .append(col).append(" AS VARCHAR(200)) = '') ");
            } else if ("NEMPTY".equals(op)) {
                where.append(" AND ").append(col).append(" IS NOT NULL AND CAST(")
                        .append(col).append(" AS VARCHAR(200)) <> '' ");
            } else if ("EQ".equals(op) || "NE".equals(op) || "GT".equals(op) || "GE".equals(op)
                    || "LT".equals(op) || "LE".equals(op)) {
                String sqlOp = "EQ".equals(op) ? " = " : "NE".equals(op) ? " <> " : "GT".equals(op) ? " > "
                        : "GE".equals(op) ? " >= " : "LT".equals(op) ? " < " : " <= ";
                if (text) {
                    where.append(" AND ").append(col).append(sqlOp).append("? ");
                    args.add(val);
                } else {
                    try {
                        args.add(new BigDecimal(val));
                    } catch (NumberFormatException e) {
                        continue; // 非数值输入直接忽略该条件，避免数据库类型转换异常
                    }
                    where.append(" AND ").append(col).append(sqlOp).append("? ");
                }
            }
        }
    }

    private List<Map<String, Object>> readRows(String table, String dataDate, String orgField, String orgName,
                                               List<String> codes) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(table)
                .append(" WHERE LOAD_DT = ? AND DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        args.add(dataDate);
        if (orgField != null && orgName != null) {
            sql.append(" AND ").append(orgField).append(" LIKE ? ");
            args.add("%" + orgName + "%");
        }
        sql.append(" ORDER BY 1 LIMIT 1000");
        return gbaseJdbcTemplate.query(sql.toString(), rs -> {
            List<Map<String, Object>> list = new ArrayList<>();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("_ROW_ID", String.valueOf(rs.getObject("ID")));
                for (String code : codes) row.put(code, rs.getObject(code));
                list.add(row);
            }
            return list;
        }, args.toArray());
    }

    private String text(Object value) {
        if (value == null) return "";
        if (value instanceof java.math.BigDecimal) {
            return ((java.math.BigDecimal) value).stripTrailingZeros().toPlainString();
        }
        return String.valueOf(value).trim();
    }

    private String rowLabel(Map<String, Object> row, List<String> codes) {
        List<String> parts = new ArrayList<>();
        for (String code : codes) {
            String v = text(row.get(code));
            if (!v.isEmpty()) parts.add(v);
            if (parts.size() == 2) break;
        }
        return parts.isEmpty() ? text(row.get("_ROW_ID")) : String.join(" / ", parts);
    }

    private String periodToDate(String period, boolean end) {
        String p = trimToNull(period);
        if (p == null) return null;
        if (p.length() == 6) {
            return end ? ReportPeriod.toDataDate(ReportPeriod.normalizePeriod(p)) : p + "01";
        }
        return ReportPeriod.toDataDate(p);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String v = value.trim();
        return v.isEmpty() ? null : v;
    }

    @Override
    public ExportFile exportTasks(List<String> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先选择要下载的报表");
        }
        LoginUser user = currentUser();
        List<ExportFile> files = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        for (String taskId : taskIds) {
            WfTask task = taskMapper.selectById(taskId);
            if (task == null) continue;
            WfInstance inst = instanceMapper.selectById(task.getInstanceId());
            if (inst == null || !"REPORT_GENERATION".equals(inst.getBizType())) continue;
            String modelId = extractModelId(inst.getBizId());
            String period = inst.getBizId() != null && inst.getBizId().contains("|")
                    ? inst.getBizId().split("\\|", 2)[1] : null;
            if (!org.springframework.util.StringUtils.hasText(modelId) || period == null) continue;
            MetaLookupApi.ModelBrief model = requireModel(modelId);
            if (!canViewTodoReport(model, inst.getId(), user)) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                        "您没有「" + model.getModelName() + "」的数据查看权限，无法下载");
            }
            List<MetaLookupApi.FieldBrief> fields = metaLookupApi.enabledFieldsOfModel(model.getId());
            List<String> headers = new ArrayList<>();
            List<String> codes = new ArrayList<>();
            for (MetaLookupApi.FieldBrief f : fields) {
                if (f.getFieldCode() == null) continue;
                codes.add(f.getFieldCode().toUpperCase());
                headers.add(f.getFieldName() == null ? f.getFieldCode() : f.getFieldName());
            }
            String normalized = ReportPeriod.normalizePeriod(period);
            String dataDate = ReportPeriod.toDataDate(normalized);
            String table = physicalTable(model);
            List<List<Object>> rows = new ArrayList<>();
            try {
                List<Object> args = new ArrayList<>();
                args.add(dataDate);
                jdbcOf(model).query("SELECT * FROM " + table + " WHERE LOAD_DT = ? AND DELETED = 0 ORDER BY 1",
                        (RowCallbackHandler) rs -> {
                            Map<String, Object> data = new LinkedHashMap<>();
                            for (String code : codes) {
                                try {
                                    data.put(code, rs.getObject(code));
                                } catch (Exception ignore) {
                                    data.put(code, null);
                                }
                            }
                            rows.add(XlsxWriter.toRow(codes, data));
                        }, args.toArray());
            } catch (DataAccessException e) {
                throw new BusinessException(ResultCode.BUSINESS_ERROR,
                        "业务库（GBase）未连通，暂时无法下载「" + model.getModelName() + "」");
            }
            String baseName = safeFileName(model.getModelName() + "_" + normalized);
            String name = baseName + ".xlsx";
            int seq = 2;
            while (!usedNames.add(name)) {
                name = baseName + "(" + seq++ + ").xlsx";
            }
            String sheetName = model.getModelName() == null ? "报表数据" : model.getModelName();
            files.add(new ExportFile(name, XLSX_TYPE, XlsxWriter.write(sheetName, headers, rows)));
        }
        if (files.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "所选任务没有可下载的报表数据");
        }
        if (files.size() == 1) return files.get(0);
        return new ExportFile("报表数据_" + java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".zip",
                ZIP_TYPE, zip(files));
    }

    private byte[] zip(List<ExportFile> files) {
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out);
            for (ExportFile f : files) {
                zip.putNextEntry(new java.util.zip.ZipEntry(f.getFileName()));
                zip.write(f.getContent());
                zip.closeEntry();
            }
            zip.finish();
            zip.close();
            return out.toByteArray();
        } catch (java.io.IOException e) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "打包下载失败：" + e.getMessage());
        }
    }

    private String safeFileName(String name) {
        if (name == null) return "report";
        return name.replaceAll("[\\\\/:*?\"<>|\\s]", "_");
    }

    private boolean isTextType(String dataType) {
        if (dataType == null) return false;
        String t = dataType.toUpperCase();
        return t.contains("CHAR") || t.contains("TEXT") || t.contains("CLOB") || t.contains("STRING");
    }

    private String columnType(ReportTodoViewVO vo, String code) {
        for (ReportTodoViewVO.Column c : vo.getColumns()) {
            if (c.getCode().equals(code)) return c.getDataType();
        }
        return null;
    }

    /** BIZ_ID = 模型ID|期次 */
    private String extractModelId(String bizId) {
        if (!org.springframework.util.StringUtils.hasText(bizId)) return null;
        int idx = bizId.indexOf('|');
        return idx > 0 ? bizId.substring(0, idx) : bizId;
    }

    /** 超管 / 该流程实例对应节点的处理人且仍拥有该节点要求的 FILL/APPROVE 表级权限 */
    private boolean canViewTodoReport(MetaLookupApi.ModelBrief model, String instanceId, LoginUser user) {
        if (user.isSuperAdmin()) return true;
        if (!org.springframework.util.StringUtils.hasText(instanceId)) return false;
        List<String> nodeCodes = jdbcTemplate.queryForList(
                "SELECT NODE_CODE FROM SYS_WF_TASK WHERE INSTANCE_ID = ? AND ASSIGNEE_ID = ? AND DELETED = 0",
                String.class, instanceId, user.getUserId());
        if (nodeCodes == null || nodeCodes.isEmpty()) return false;
        boolean approve = nodeCodes.stream().anyMatch(c -> !"REPORT_GENERATION_TODO".equals(c));
        String action = approve ? ModelPermissionChecker.ACTION_APPROVE : ModelPermissionChecker.ACTION_FILL;
        return modelPermissionService.has(user.getUserId(), model.getId(), action);
    }

    private MetaLookupApi.ModelBrief requireModel(String modelId) {
        MetaLookupApi.ModelBrief model = metaLookupApi.model(modelId);
        if (model == null || model.getTableName() == null) throw new BusinessException(ResultCode.PARAM_ERROR, "模型不存在或未配置表名");
        return model;
    }

    private boolean isGbase(MetaLookupApi.ModelBrief model) {
        return "GBASE".equalsIgnoreCase(model.getDataLayer());
    }

    /** GBASE 模型读写 REPORT 表（_R），DM 模型读写元数据配置的表名 */
    private String physicalTable(MetaLookupApi.ModelBrief model) {
        String base = safeColumn(model.getTableName());
        return isGbase(model) ? safeColumn(TableNaming.reportTable(base)) : base;
    }

    private JdbcTemplate jdbcOf(MetaLookupApi.ModelBrief model) {
        return isGbase(model) ? gbaseJdbcTemplate : jdbcTemplate;
    }

    /** 保存前把日期字段统一解析为 JDBC 日期/时间类型，非法值直接返回参数错误给前端 */
    private void normalizeDateValues(String modelId, Map<String, Object> values) {
        if (values == null || values.isEmpty()) return;
        List<MetaLookupApi.FieldBrief> fieldList = metaLookupApi.fieldsOfModel(modelId);
        if (fieldList == null || fieldList.isEmpty()) return;
        Map<String, MetaLookupApi.FieldBrief> fields = new HashMap<>();
        for (MetaLookupApi.FieldBrief f : fieldList) {
            if (f != null && StringUtils.hasText(f.getFieldCode())) {
                fields.put(f.getFieldCode().toUpperCase(Locale.ROOT), f);
            }
        }
        for (Map.Entry<String, Object> e : values.entrySet()) {
            if (e.getKey() == null) continue;
            MetaLookupApi.FieldBrief field = fields.get(e.getKey().toUpperCase(Locale.ROOT));
            if (field == null || !StringUtils.hasText(field.getDataType())) continue;
            String type = field.getDataType().toUpperCase(Locale.ROOT);
            if (!"DATE".equals(type) && !"TIMESTAMP".equals(type)) continue;
            Object value = e.getValue();
            if (value == null || value instanceof java.util.Date || value instanceof LocalDateTime) continue;
            String label = StringUtils.hasText(field.getFieldName()) ? field.getFieldName() : field.getFieldCode();
            if (!(value instanceof String)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "字段「" + label + "」日期值格式不正确：" + value);
            }
            String text = ((String) value).trim();
            if (text.isEmpty()) {
                e.setValue(null);
                continue;
            }
            try {
                e.setValue("DATE".equals(type) ? parseDateValue(text) : parseTimestampValue(text));
            } catch (DateTimeParseException ex) {
                throw new BusinessException(ResultCode.PARAM_ERROR,
                        "字段「" + label + "」日期格式不正确，应为 "
                                + ("DATE".equals(type) ? "yyyy-MM-dd" : "yyyy-MM-dd HH:mm:ss")
                                + "：" + text);
            }
        }
    }

    private java.sql.Date parseDateValue(String text) {
        String value = text.replace('/', '-').replace('.', '-').trim();
        int split = value.indexOf('T');
        if (split < 0) split = value.indexOf(' ');
        if (split > 0) value = value.substring(0, split);
        LocalDate date = value.matches("\\d{8}")
                ? LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE)
                : LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
        return java.sql.Date.valueOf(date);
    }

    private java.sql.Timestamp parseTimestampValue(String text) {
        String value = text.replace('/', '-').replace('T', ' ').trim();
        if (value.matches("\\d{8}")) {
            value = value.substring(0, 4) + "-" + value.substring(4, 6) + "-" + value.substring(6, 8) + " 00:00:00";
        } else if (value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            value = value + " 00:00:00";
        } else if (value.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}")) {
            value = value + ":00";
        }
        return java.sql.Timestamp.valueOf(LocalDateTime.parse(value, TIMESTAMP_SECOND_FORMAT));
    }

    private Set<String> allowedColumns(String modelId) {
        Set<String> cols = new HashSet<>();
        List<MetaLookupApi.FieldBrief> fields = metaLookupApi.fieldsOfModel(modelId);
        if (fields != null) for (MetaLookupApi.FieldBrief f : fields) cols.add(f.getFieldCode().toUpperCase());
        return cols;
    }

    private String safeColumn(String name) {
        if (name == null || !SAFE_IDENT.matcher(name).matches()) throw new BusinessException(ResultCode.PARAM_ERROR, "非法标识符: " + name);
        return name.toUpperCase();
    }

    private void checkBatchEditable(String batchId) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM SYS_REPORT_BATCH WHERE ID=? AND STATUS=? AND DELETED=0",
                Long.class, batchId, STATUS_DRAFT);
        if (count == null || count == 0) throw new BusinessException(ResultCode.PARAM_ERROR, "批次不存在或非草稿状态，不可编辑");
    }

    /** 保存后执行实时校验，校验失败不影响数据保存 */
    private void runRealtimeValidation(String batchId, String modelId, String dataId) {
        try {
            RealtimeRequest request = new RealtimeRequest();
            request.setBatchId(batchId);
            request.setModelId(modelId);
            request.setDataId(dataId);
            validationService.realtime(request);
        } catch (Exception e) {
            log.warn("实时校验执行失败 dataId={}: {}", dataId, e.getMessage());
        }
    }

    private void recordChange(String batchId, String modelId, String dataId, String type,
                              Map<String, Object> before, Map<String, Object> after, LoginUser user) {
        DataChange change = new DataChange();
        change.setBatchId(batchId);
        change.setModelId(modelId);
        change.setDataId(dataId);
        change.setChangeType(type);
        change.setBeforeJson(toJson(before));
        change.setAfterJson(toJson(after));
        change.setOperatorId(user.getUserId());
        change.setOperatorName(user.getRealName());
        change.setCreateTime(LocalDateTime.now());
        dataChangeMapper.insert(change);
    }

    private String toJson(Map<String, Object> map) {
        if (map == null) return null;
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("\"").append(e.getKey()).append("\":");
            Object v = e.getValue();
            if (v == null) sb.append("null");
            else sb.append("\"").append(String.valueOf(v).replace("\\", "\\\\").replace("\"", "\\\"")).append("\"");
        }
        return sb.append("}").toString();
    }

    private LoginUser currentUser() {
        LoginUser user = UserContext.get();
        if (user == null) throw new BusinessException(ResultCode.UNAUTHORIZED);
        return user;
    }
}
