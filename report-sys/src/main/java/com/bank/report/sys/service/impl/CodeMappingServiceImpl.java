package com.bank.report.sys.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.sys.service.CodeMappingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 映射字典实现。 */
@Service
public class CodeMappingServiceImpl implements CodeMappingService {

    /** 与建表字段一一对应（不含公共字段）；前两位为目标表码值/名称 */
    private static final List<String> FIELDS = Arrays.asList(
            "TARGET_CODE_ID", "TARGET_CODE_NAME",
            "TAG_CODE_FROM_TAB", "TAG_CODE_TAB_NAME", "TAG_CODE_COLUMN", "TAG_CODE_COLUMN_NAME",
            "TAG_SYS_ID", "TAG_CODE_TYPE_ID", "DS_CODE_ID", "DS_CODE_NAME", "DS_CODE_FROM_TAB",
            "DS_CODE_TYPE_ID", "DS_CODE_TYPE_NAME", "DS_PARENT_CODE_ID", "SRC_CODE_ID", "SRC_CODE_NAME",
            "SRC_CODE_FROM_TAB", "SRC_CODE_TYPE_ID", "SRC_CODE_TYPE_NAME", "SRC_SYS_ID", "SRC_PARENT_CODE_ID");

    private static final java.util.Set<String> ALLOWED = new java.util.HashSet<>(FIELDS);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public PageResult<Map<String, Object>> page(Integer pageNum, Integer pageSize, String keyword, String tagSysId,
                                                String codeType, String filters, String sortField, String sortOrder) {
        int pn = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int ps = pageSize == null || pageSize < 1 ? 20 : pageSize;
        StringBuilder where = new StringBuilder(" WHERE DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        appendBaseFilters(where, args, keyword, tagSysId, codeType);
        for (DictQuerySupport.Filter f : DictQuerySupport.parseFilters(filters, ALLOWED)) {
            DictQuerySupport.appendColumnFilter(where, args, f);
        }
        String order = DictQuerySupport.orderClause(sortField, sortOrder, ALLOWED, " ORDER BY CREATE_TIME DESC");
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM SYS_CODE_MAPPING" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps); pageArgs.add((pn - 1) * ps);
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT * FROM SYS_CODE_MAPPING" + where + order + " LIMIT ? OFFSET ?",
                (rs, i) -> row(rs), pageArgs.toArray());
        return new PageResult<>(rows, total == null ? 0 : total, ps, pn);
    }

    @Override
    public List<String> columnValues(String field, String keyword, String tagSysId, String codeType) {
        String col = DictQuerySupport.allowedColumn(field, ALLOWED);
        if (col == null) return java.util.Collections.emptyList();
        StringBuilder where = new StringBuilder(" WHERE DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        appendBaseFilters(where, args, keyword, tagSysId, codeType);
        List<String> rows = jdbcTemplate.query(
                "SELECT DISTINCT " + col + " FROM SYS_CODE_MAPPING" + where + " ORDER BY " + col,
                (rs, i) -> rs.getString(1), args.toArray());
        return DictQuerySupport.normalizeValues(rows);
    }

    private void appendBaseFilters(StringBuilder where, List<Object> args, String keyword,
                                   String tagSysId, String codeType) {
        if (StringUtils.hasText(keyword)) {
            where.append(" AND (TARGET_CODE_ID LIKE ? OR TARGET_CODE_NAME LIKE ? OR TAG_CODE_FROM_TAB LIKE ?"
                    + " OR TAG_CODE_TAB_NAME LIKE ? OR TAG_CODE_COLUMN LIKE ? OR DS_CODE_ID LIKE ? OR SRC_CODE_ID LIKE ?) ");
            String kw = "%" + keyword.trim() + "%";
            for (int i = 0; i < 7; i++) args.add(kw);
        }
        if (StringUtils.hasText(tagSysId)) {
            where.append(" AND TAG_SYS_ID = ? "); args.add(tagSysId.trim());
        }
        if (StringUtils.hasText(codeType)) {
            where.append(" AND TAG_CODE_TYPE_ID = ? "); args.add(codeType.trim());
        }
    }

    @Override
    public Map<String, Object> get(String id) {
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT * FROM SYS_CODE_MAPPING WHERE ID = ? AND DELETED = 0", (rs, i) -> row(rs), id);
        return rows.isEmpty() ? new LinkedHashMap<>() : rows.get(0);
    }

    @Override
    @Transactional
    public void save(Map<String, Object> data) {
        String id = str(data.get("id"));
        List<Object> values = new ArrayList<>();
        for (String f : FIELDS) values.add(data.get(f.toLowerCase()) != null ? str(data.get(f.toLowerCase())) : data.get(f));
        if (StringUtils.hasText(id)) {
            StringBuilder set = new StringBuilder();
            List<Object> args = new ArrayList<>();
            for (int i = 0; i < FIELDS.size(); i++) {
                if (i > 0) set.append(", ");
                set.append(FIELDS.get(i)).append(" = ?");
                args.add(values.get(i));
            }
            set.append(", UPDATE_TIME = ?");
            args.add(java.sql.Timestamp.valueOf(LocalDateTime.now()));
            args.add(id);
            jdbcTemplate.update("UPDATE SYS_CODE_MAPPING SET " + set + " WHERE ID = ?", args.toArray());
        } else {
            StringBuilder cols = new StringBuilder("ID, ");
            StringBuilder marks = new StringBuilder("?, ");
            List<Object> args = new ArrayList<>();
            args.add(UUID.randomUUID().toString().replace("-", ""));
            for (int i = 0; i < FIELDS.size(); i++) {
                if (i > 0) { cols.append(", "); marks.append(", "); }
                cols.append(FIELDS.get(i));
                marks.append("?");
                args.add(values.get(i));
            }
            cols.append(", CREATE_TIME, DELETED");
            marks.append(", ?, 0");
            args.add(java.sql.Timestamp.valueOf(LocalDateTime.now()));
            jdbcTemplate.update("INSERT INTO SYS_CODE_MAPPING (" + cols + ") VALUES (" + marks + ")", args.toArray());
        }
    }

    @Override
    public void delete(String id) {
        jdbcTemplate.update("UPDATE SYS_CODE_MAPPING SET DELETED = 1 WHERE ID = ?", id);
    }

    private Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("ID"));
        for (String f : FIELDS) m.put(f.toLowerCase(), rs.getString(f));
        return m;
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
