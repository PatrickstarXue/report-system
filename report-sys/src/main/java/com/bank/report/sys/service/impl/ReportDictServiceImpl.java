package com.bank.report.sys.service.impl;

import com.bank.report.common.api.PageResult;
import com.bank.report.common.security.UserContext;
import com.bank.report.sys.service.ReportDictService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 报表字典实现。
 */
@Service
public class ReportDictServiceImpl implements ReportDictService {

    private static final Logger log = LoggerFactory.getLogger(ReportDictServiceImpl.class);

    private static final String[] COLS = {
            "MODULE_CODE", "TABLE_NAME_EN", "TABLE_NAME_CN", "FIELD_SEQ", "FIELD_NAME_EN",
            "FIELD_NAME_CN", "FIELD_TYPE", "PRIMARY_KEY_FLG", "NULLABLE_FLG"
    };
    private static final String[] HEADERS = {
            "模块代码", "业务模块表英文名", "表中文名", "字段序号", "字段英文名",
            "字段中文名", "字段类型", "主键", "是否允许空值"
    };

    private static final java.util.Set<String> ALLOWED = new java.util.HashSet<>(java.util.Arrays.asList(COLS));

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public PageResult<Map<String, Object>> page(Integer pageNum, Integer pageSize, String keyword,
                                                String filters, String sortField, String sortOrder) {
        int pn = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int ps = pageSize == null || pageSize < 1 ? 20 : pageSize;
        StringBuilder where = new StringBuilder(" WHERE DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, keyword);
        for (DictQuerySupport.Filter f : DictQuerySupport.parseFilters(filters, ALLOWED)) {
            DictQuerySupport.appendColumnFilter(where, args, f);
        }
        String order = DictQuerySupport.orderClause(sortField, sortOrder, ALLOWED,
                " ORDER BY MODULE_CODE, TABLE_NAME_EN, FIELD_SEQ");
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM SYS_REPORT_DICT" + where, Long.class, args.toArray());
        String sql = "SELECT * FROM SYS_REPORT_DICT" + where + order + " LIMIT ? OFFSET ?";
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(ps);
        pageArgs.add((pn - 1) * ps);
        List<Map<String, Object>> rows = jdbcTemplate.query(sql, (rs, i) -> row(rs), pageArgs.toArray());
        return new PageResult<>(rows, total == null ? 0 : total, ps, pn);
    }

    @Override
    public List<String> columnValues(String field, String keyword) {
        String col = DictQuerySupport.allowedColumn(field, ALLOWED);
        if (col == null) return java.util.Collections.emptyList();
        StringBuilder where = new StringBuilder(" WHERE DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, keyword);
        List<String> rows = jdbcTemplate.query(
                "SELECT DISTINCT " + col + " FROM SYS_REPORT_DICT" + where + " ORDER BY " + col,
                (rs, i) -> rs.getString(1), args.toArray());
        return DictQuerySupport.normalizeValues(rows);
    }

    private void appendKeyword(StringBuilder where, List<Object> args, String keyword) {
        if (StringUtils.hasText(keyword)) {
            String kw = "%" + keyword.trim() + "%";
            where.append(" AND (MODULE_CODE LIKE ? OR TABLE_NAME_EN LIKE ? OR TABLE_NAME_CN LIKE ?"
                    + " OR FIELD_NAME_EN LIKE ? OR FIELD_NAME_CN LIKE ?) ");
            args.add(kw); args.add(kw); args.add(kw); args.add(kw); args.add(kw);
        }
    }

    @Override
    @Transactional
    public int sync() {
        String batch = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT m.MODULE_CODE, mo.TABLE_NAME AS TABLE_NAME_EN, mo.MODEL_NAME AS TABLE_NAME_CN,"
                        + " f.SORT_NO AS FIELD_SEQ, f.FIELD_CODE AS FIELD_NAME_EN, f.FIELD_NAME AS FIELD_NAME_CN,"
                        + " CASE WHEN f.DATA_PRECISION IS NOT NULL AND f.DATA_PRECISION > 0"
                        + "   THEN f.DATA_TYPE || '(' || f.DATA_PRECISION || ',' || f.DATA_LENGTH || ')'"
                        + "   WHEN f.DATA_LENGTH IS NOT NULL AND f.DATA_LENGTH > 0"
                        + "   THEN f.DATA_TYPE || '(' || f.DATA_LENGTH || ')'"
                        + "   ELSE f.DATA_TYPE END AS FIELD_TYPE,"
                        + " CASE WHEN f.PRIMARY_KEY_FLG = 1 THEN '是' ELSE '否' END AS PRIMARY_KEY_FLG,"
                        + " CASE WHEN f.NULLABLE = 1 THEN '是' ELSE '否' END AS NULLABLE_FLG"
                        + " FROM SYS_META_MODULE m"
                        + " JOIN SYS_META_MODEL mo ON mo.MODULE_ID = m.ID AND mo.DELETED = 0"
                        + " JOIN SYS_META_FIELD f ON f.MODEL_ID = mo.ID AND f.DELETED = 0"
                        + " WHERE m.DELETED = 0 AND m.STATUS = 1"
                        + " ORDER BY m.MODULE_CODE, mo.TABLE_NAME, f.SORT_NO",
                (rs, i) -> {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("MODULE_CODE", rs.getString("MODULE_CODE"));
                    r.put("TABLE_NAME_EN", rs.getString("TABLE_NAME_EN"));
                    r.put("TABLE_NAME_CN", rs.getString("TABLE_NAME_CN"));
                    r.put("FIELD_SEQ", rs.getInt("FIELD_SEQ"));
                    r.put("FIELD_NAME_EN", rs.getString("FIELD_NAME_EN"));
                    r.put("FIELD_NAME_CN", rs.getString("FIELD_NAME_CN"));
                    r.put("FIELD_TYPE", rs.getString("FIELD_TYPE"));
                    r.put("PRIMARY_KEY_FLG", rs.getString("PRIMARY_KEY_FLG"));
                    r.put("NULLABLE_FLG", rs.getString("NULLABLE_FLG"));
                    return r;
                });
        jdbcTemplate.update("DELETE FROM SYS_REPORT_DICT WHERE DELETED = 0");
        String user = currentUser();
        String sql = "INSERT INTO SYS_REPORT_DICT (ID, MODULE_CODE, TABLE_NAME_EN, TABLE_NAME_CN, FIELD_SEQ,"
                + " FIELD_NAME_EN, FIELD_NAME_CN, FIELD_TYPE, PRIMARY_KEY_FLG, NULLABLE_FLG, SYNC_BATCH,"
                + " CREATE_TIME, DELETED) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,0)";
        for (Map<String, Object> r : rows) {
            jdbcTemplate.update(sql,
                    UUID.randomUUID().toString().replace("-", ""),
                    r.get("MODULE_CODE"), r.get("TABLE_NAME_EN"), r.get("TABLE_NAME_CN"),
                    r.get("FIELD_SEQ"), r.get("FIELD_NAME_EN"), r.get("FIELD_NAME_CN"),
                    r.get("FIELD_TYPE"), r.get("PRIMARY_KEY_FLG"), r.get("NULLABLE_FLG"),
                    batch, new java.sql.Timestamp(System.currentTimeMillis()));
        }
        log.info("报表字典同步完成 batch={} rows={} user={}", batch, rows.size(), user);
        return rows.size();
    }

    @Override
    public Map<String, Object> lastSync() {
        List<Map<String, Object>> list = jdbcTemplate.query(
                "SELECT SYNC_BATCH, MAX(CREATE_TIME) AS SYNC_TIME, COUNT(1) AS ROW_COUNT"
                        + " FROM SYS_REPORT_DICT WHERE DELETED = 0 GROUP BY SYNC_BATCH"
                        + " ORDER BY SYNC_TIME DESC LIMIT 1",
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("syncBatch", rs.getString("SYNC_BATCH"));
                    java.sql.Timestamp t = rs.getTimestamp("SYNC_TIME");
                    m.put("syncTime", t == null ? null : t.toLocalDateTime().toString());
                    m.put("rowCount", rs.getLong("ROW_COUNT"));
                    return m;
                });
        return list.isEmpty() ? new LinkedHashMap<>() : list.get(0);
    }

    @Override
    public byte[] export(String keyword) {
        StringBuilder where = new StringBuilder(" WHERE DELETED = 0 ");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(keyword)) {
            String kw = "%" + keyword.trim() + "%";
            where.append(" AND (MODULE_CODE LIKE ? OR TABLE_NAME_EN LIKE ? OR TABLE_NAME_CN LIKE ?"
                    + " OR FIELD_NAME_EN LIKE ? OR FIELD_NAME_CN LIKE ?) ");
            args.add(kw); args.add(kw); args.add(kw); args.add(kw); args.add(kw);
        }
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT * FROM SYS_REPORT_DICT" + where + " ORDER BY MODULE_CODE, TABLE_NAME_EN, FIELD_SEQ",
                (rs, i) -> row(rs), args.toArray());
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("报表字典");
            CellStyle headStyle = wb.createCellStyle();
            Font font = wb.createFont();
            font.setBold(true);
            headStyle.setFont(font);
            Row head = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell c = head.createCell(i);
                c.setCellValue(HEADERS[i]);
                c.setCellStyle(headStyle);
            }
            for (int i = 0; i < rows.size(); i++) {
                Map<String, Object> r = rows.get(i);
                Row row = sheet.createRow(i + 1);
                for (int j = 0; j < COLS.length; j++) {
                    Object v = r.get(COLS[j]);
                    row.createCell(j).setCellValue(v == null ? "" : String.valueOf(v));
                }
            }
            for (int i = 0; i < HEADERS.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("导出报表字典失败", e);
        }
    }

    private Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getString("ID"));
        for (String c : COLS) {
            Object v = rs.getObject(c);
            m.put(c, v == null ? "" : String.valueOf(v));
        }
        java.sql.Timestamp t = rs.getTimestamp("CREATE_TIME");
        m.put("createTime", t == null ? null : t.toLocalDateTime().toString());
        return m;
    }

    private String currentUser() {
        try {
            return UserContext.get() == null ? "system" : UserContext.get().getUsername();
        } catch (Exception e) {
            return "system";
        }
    }
}
