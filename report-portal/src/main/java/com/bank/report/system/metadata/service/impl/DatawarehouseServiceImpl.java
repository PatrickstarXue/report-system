package com.bank.report.system.metadata.service.impl;

import com.bank.report.common.api.ResultCode;
import com.bank.report.common.exception.BusinessException;
import com.bank.report.system.metadata.dto.DatawarehouseExecuteRequest;
import com.bank.report.system.metadata.dto.DatawarehouseExecuteVO;
import com.bank.report.system.metadata.entity.DatawarehouseStrategy;
import com.bank.report.system.metadata.mapper.DatawarehouseStrategyMapper;
import com.bank.report.system.metadata.service.DatawarehouseService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;

import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class DatawarehouseServiceImpl extends ServiceImpl<DatawarehouseStrategyMapper, DatawarehouseStrategy>
        implements DatawarehouseService {

    private static final String ALLOWED_SQL =
            "(?is)^\\s*(SELECT|INSERT|UPDATE|DELETE)\\s+.*";
    private static final String FORBIDDEN_SQL =
            "(?i).*\\b(DROP|TRUNCATE|ALTER|CREATE|GRANT|REVOKE|CALL|EXECUTE)\\b.*";

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;

    @Override
    public DatawarehouseExecuteVO execute(DatawarehouseExecuteRequest request) {
        if (request == null) throw new BusinessException(ResultCode.PARAM_ERROR, "请求不能为空");
        String sql = checkSql(request.getSqlType(), request.getSqlText());
        Object[] args = parseParams(request.getParams(), sql);
        JdbcTemplate jdbc = "GBASE".equalsIgnoreCase(request.getDbType()) ? gbaseJdbcTemplate : jdbcTemplate;

        DatawarehouseExecuteVO vo = new DatawarehouseExecuteVO();
        vo.setExecutedSql(sql);
        try {
            if ("SELECT".equalsIgnoreCase(request.getSqlType())) {
                String query = "SELECT * FROM (" + sql + ") DW_Q LIMIT 100";
                QueryResult result = jdbc.query(query,
                        (ResultSetExtractor<QueryResult>) rs -> readRows(rs), args);
                vo.setColumns(result.columns);
                vo.setRows(result.rows);
                vo.setMessage("返回 " + result.rows.size() + " 条，最多 100 条");
            } else {
                vo.setAffected(jdbc.update(sql, args));
                vo.setMessage("影响 " + vo.getAffected() + " 行");
            }
        } catch (DataAccessException e) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "SQL 执行失败：" + e.getMessage());
        }
        return vo;
    }

    @Override
    public void saveStrategy(DatawarehouseStrategy strategy) {
        if (strategy == null || strategy.getStrategyName() == null || strategy.getStrategyName().trim().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "策略名称不能为空");
        }
        checkSql(strategy.getSqlType(), strategy.getSqlText());
        if (strategy.getStatus() == null) strategy.setStatus(1);
        if (strategy.getId() == null || strategy.getId().trim().isEmpty()) {
            strategy.setId(null);
            save(strategy);
        } else {
            updateById(strategy);
        }
    }

    private String checkSql(String sqlType, String sqlText) {
        String type = sqlType == null ? "" : sqlType.trim().toUpperCase(Locale.ROOT);
        if (!type.matches("SELECT|INSERT|UPDATE|DELETE")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "策略类型只能是 SELECT/INSERT/UPDATE/DELETE");
        }
        String sql = sqlText == null ? "" : sqlText.trim();
        while (sql.endsWith(";")) sql = sql.substring(0, sql.length() - 1).trim();
        if (sql.isEmpty()) throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 不能为空");
        if (sql.contains(";")) throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持执行单条 SQL");
        if (!sql.matches(ALLOWED_SQL) || sql.matches(FORBIDDEN_SQL)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持 SELECT/INSERT/UPDATE/DELETE，且不能包含 DDL 或过程调用");
        }
        return sql;
    }

    private Object[] parseParams(String params, String sql) {
        if (params == null || params.trim().isEmpty()) return new Object[0];
        String[] parts = params.split(",", -1);
        Object[] args = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String v = parts[i].trim();
            args[i] = v.isEmpty() ? null : v;
        }
        int marks = 0;
        for (int i = 0; i < sql.length(); i++) if (sql.charAt(i) == '?') marks++;
        if (marks != args.length) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "参数个数与 SQL 中的 ? 数量不一致");
        }
        return args;
    }

    private static class QueryResult {
        private final List<String> columns = new ArrayList<>();
        private final List<Map<String, Object>> rows = new ArrayList<>();
    }

    private QueryResult readRows(ResultSet rs) throws java.sql.SQLException {
        ResultSetMetaData md = rs.getMetaData();
        int count = md.getColumnCount();
        List<String> columns = new ArrayList<>();
        for (int i = 1; i <= count; i++) columns.add(md.getColumnLabel(i).toUpperCase(Locale.ROOT));
        QueryResult result = new QueryResult();
        result.columns.addAll(columns);
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= count; i++) {
                Object value = rs.getObject(i);
                if (value instanceof Timestamp) value = value.toString();
                else if (value instanceof java.sql.Date) value = value.toString();
                else if (value instanceof Clob) {
                    try { value = ((Clob) value).getSubString(1, (int) ((Clob) value).length()); }
                    catch (Exception ignore) { value = null; }
                }
                row.put(columns.get(i - 1), value);
            }
            result.rows.add(row);
        }
        return result;
    }
}
