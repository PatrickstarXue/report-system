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
import org.springframework.util.StringUtils;

import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 数据仓库策略执行。
 *
 * 安全约束：
 * 1. 执行接口只接受已保存的策略 ID（预注册策略），不再直接执行请求体里的 SQL；
 * 2. 保存与执行时对 SQL 做词法级审计：仅允许 SELECT/INSERT/UPDATE/DELETE 单条语句，
 *    禁止注释、可执行注释、变量、DDL/DCL、文件读写与函数调用；
 * 3. 表引用白名单：只允许访问 RPT_ 开头的业务表，禁止 SYS_/DBA_ 等系统表与元数据表；
 * 4. UPDATE/DELETE 必须带 WHERE 条件，SELECT 禁止 INTO 子句（防止导出文件）。
 */
@Service
public class DatawarehouseServiceImpl extends ServiceImpl<DatawarehouseStrategyMapper, DatawarehouseStrategy>
        implements DatawarehouseService {

    /** 表白名单：仅允许访问 RPT_ 开头的报表业务表 */
    private static final Pattern ALLOWED_TABLE = Pattern.compile("(?i)^RPT_[A-Z0-9_]+$");
    private static final Set<String> SQL_TYPES = new HashSet<>(Arrays.asList("SELECT", "INSERT", "UPDATE", "DELETE"));
    /** 全文禁用关键字：DDL/DCL/文件导出/会话控制等 */
    private static final Set<String> FORBIDDEN_WORDS = new HashSet<>(Arrays.asList(
            "DROP", "TRUNCATE", "ALTER", "CREATE", "GRANT", "REVOKE", "RENAME", "CALL", "EXEC",
            "EXECUTE", "PREPARE", "DEALLOCATE", "SHUTDOWN", "LOCK", "UNLOCK", "HANDLER", "LOAD",
            "OUTFILE", "DUMPFILE", "LOAD_FILE", "SLEEP", "BENCHMARK", "SHOW", "USE", "KILL",
            "FLUSH", "INSTALL", "UNINSTALL", "INFORMATION_SCHEMA", "PERFORMANCE_SCHEMA",
            "MYSQL", "SYSDBA"));
    /** 禁止访问的系统对象前缀 */
    private static final List<String> FORBIDDEN_PREFIXES = Arrays.asList(
            "SYS_", "DBA_", "V$", "GV$", "DBMS_", "UTL_");
    /** FROM 子句后的别名/子句边界词（避免把子句关键字当表别名吞掉） */
    private static final Set<String> CLAUSE_WORDS = new HashSet<>(Arrays.asList(
            "WHERE", "GROUP", "ORDER", "LIMIT", "HAVING", "UNION", "INTERSECT", "EXCEPT", "JOIN",
            "LEFT", "RIGHT", "INNER", "OUTER", "CROSS", "FULL", "ON", "USING", "SET", "VALUES",
            "FOR", "INTO", "WINDOW", "RETURNING", "OFFSET", "FETCH"));

    private static final int TK_WORD = 1;
    private static final int TK_SYMBOL = 2;
    private static final int TK_LITERAL = 3;
    private static final int TK_NUMBER = 4;
    private static final int TK_PARAM = 5;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired
    @Qualifier("gbaseJdbcTemplate")
    private JdbcTemplate gbaseJdbcTemplate;

    @Override
    public DatawarehouseExecuteVO execute(DatawarehouseExecuteRequest request) {
        if (request == null || !StringUtils.hasText(request.getStrategyId())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请先保存并选择策略后再执行");
        }
        DatawarehouseStrategy strategy = getById(request.getStrategyId().trim());
        if (strategy == null) {
            throw new BusinessException(ResultCode.DATA_NOT_FOUND, "策略不存在");
        }
        if (Integer.valueOf(0).equals(strategy.getStatus())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "策略已停用");
        }
        String dbType = strategy.getDbType() == null ? "" : strategy.getDbType().trim().toUpperCase(Locale.ROOT);
        if (!"DM".equals(dbType) && !"GBASE".equals(dbType)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "策略数据源仅支持 DM 或 GBASE");
        }
        String sqlType = strategy.getSqlType() == null ? "" : strategy.getSqlType().trim().toUpperCase(Locale.ROOT);
        String sql = checkSql(sqlType, strategy.getSqlText());
        Object[] args = parseParams(strategy.getParamText(), sql);
        JdbcTemplate jdbc = "GBASE".equals(dbType) ? gbaseJdbcTemplate : jdbcTemplate;

        DatawarehouseExecuteVO vo = new DatawarehouseExecuteVO();
        vo.setExecutedSql(sql);
        try {
            if ("SELECT".equals(sqlType)) {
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
    public String saveStrategy(DatawarehouseStrategy strategy) {
        if (strategy == null || strategy.getStrategyName() == null || strategy.getStrategyName().trim().isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "策略名称不能为空");
        }
        String dbType = strategy.getDbType() == null ? "" : strategy.getDbType().trim().toUpperCase(Locale.ROOT);
        if (!"DM".equals(dbType) && !"GBASE".equals(dbType)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "策略数据源仅支持 DM 或 GBASE");
        }
        strategy.setDbType(dbType);
        String sqlType = strategy.getSqlType() == null ? "" : strategy.getSqlType().trim().toUpperCase(Locale.ROOT);
        strategy.setSqlType(sqlType);
        String sql = checkSql(sqlType, strategy.getSqlText());
        strategy.setSqlText(sql);
        if (strategy.getStatus() == null) strategy.setStatus(1);
        if (strategy.getId() == null || strategy.getId().trim().isEmpty()) {
            strategy.setId(null);
            save(strategy);
        } else {
            updateById(strategy);
        }
        return strategy.getId();
    }

    private String checkSql(String sqlType, String sqlText) {
        String type = sqlType == null ? "" : sqlType.trim().toUpperCase(Locale.ROOT);
        if (!SQL_TYPES.contains(type)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "策略类型只能是 SELECT/INSERT/UPDATE/DELETE");
        }
        String sql = sqlText == null ? "" : sqlText.trim();
        while (sql.endsWith(";")) sql = sql.substring(0, sql.length() - 1).trim();
        if (sql.isEmpty()) throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 不能为空");
        List<Token> tokens = tokenize(sql);
        if (tokens.isEmpty() || tokens.get(0).kind != TK_WORD || !type.equals(tokens.get(0).text)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 语句类型必须与策略类型 " + type + " 一致");
        }
        validateTokens(type, tokens);
        return sql;
    }

    private void validateTokens(String type, List<Token> tokens) {
        for (Token t : tokens) {
            if (t.kind != TK_WORD) continue;
            if (FORBIDDEN_WORDS.contains(t.text)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 包含禁用关键字: " + t.text);
            }
            for (String prefix : FORBIDDEN_PREFIXES) {
                if (t.text.startsWith(prefix)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 禁止访问系统表/对象: " + t.text);
                }
            }
        }
        if ("SELECT".equals(type)) {
            for (Token t : tokens) {
                if (t.kind == TK_WORD && "INTO".equals(t.text)) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "SELECT 不允许使用 INTO 子句");
                }
            }
        } else if ("INSERT".equals(type)) {
            if (tokens.size() < 3 || tokens.get(1).kind != TK_WORD || !"INTO".equals(tokens.get(1).text)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "INSERT 仅支持 INSERT INTO <RPT_表> ...");
            }
            checkTableRef(tokens, 2);
        } else if ("UPDATE".equals(type)) {
            checkTableRef(tokens, 1);
            if (!containsWord(tokens, "WHERE")) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "UPDATE 必须包含 WHERE 条件");
            }
        } else if ("DELETE".equals(type)) {
            if (tokens.size() < 3 || tokens.get(1).kind != TK_WORD || !"FROM".equals(tokens.get(1).text)) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "DELETE 仅支持 DELETE FROM <RPT_表> WHERE ...");
            }
            checkTableRef(tokens, 2);
            if (!containsWord(tokens, "WHERE")) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "DELETE 必须包含 WHERE 条件");
            }
        }

        // 扫描全部 FROM / JOIN 表引用（含子查询）；跳过函数括号内的 FROM（如 EXTRACT(... FROM ...)）
        Deque<Boolean> selectCtx = new ArrayDeque<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.kind == TK_SYMBOL && "(".equals(t.text)) {
                boolean isSelect = i + 1 < tokens.size() && tokens.get(i + 1).kind == TK_WORD
                        && "SELECT".equals(tokens.get(i + 1).text);
                selectCtx.push(isSelect);
                continue;
            }
            if (t.kind == TK_SYMBOL && ")".equals(t.text)) {
                if (selectCtx.isEmpty()) {
                    throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 括号不匹配");
                }
                selectCtx.pop();
                continue;
            }
            if (t.kind != TK_WORD) continue;
            boolean inSelectScope = selectCtx.isEmpty() || selectCtx.peek();
            if (!inSelectScope) continue;
            if ("JOIN".equals(t.text)) {
                int next = i + 1;
                if (next < tokens.size() && tokens.get(next).kind == TK_WORD && "LATERAL".equals(tokens.get(next).text)) {
                    next++;
                }
                if (next < tokens.size() && tokens.get(next).kind == TK_SYMBOL && "(".equals(tokens.get(next).text)) {
                    continue;
                }
                checkTableRef(tokens, next);
            } else if ("FROM".equals(t.text)) {
                int j = i + 1;
                while (j < tokens.size()) {
                    Token tj = tokens.get(j);
                    if (tj.kind == TK_SYMBOL && "(".equals(tj.text)) {
                        j = skipParenthesized(tokens, j);
                    } else if (tj.kind == TK_WORD) {
                        checkTableRef(tokens, j);
                        j++;
                    } else {
                        break;
                    }
                    // 跳过 AS alias 或裸别名
                    if (j < tokens.size() && tokens.get(j).kind == TK_WORD && "AS".equals(tokens.get(j).text)) {
                        j += 2;
                    } else if (j < tokens.size() && tokens.get(j).kind == TK_WORD
                            && !CLAUSE_WORDS.contains(tokens.get(j).text)) {
                        j++;
                    }
                    // 逗号连接的多表
                    if (j < tokens.size() && tokens.get(j).kind == TK_SYMBOL && ",".equals(tokens.get(j).text)) {
                        j++;
                        continue;
                    }
                    break;
                }
            }
        }
        if (!selectCtx.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 括号不匹配");
        }
    }

    private void checkTableRef(List<Token> tokens, int idx) {
        if (idx >= tokens.size() || tokens.get(idx).kind != TK_WORD) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "无法识别 SQL 中的表引用");
        }
        String table = tokens.get(idx).text;
        if (idx + 1 < tokens.size() && tokens.get(idx + 1).kind == TK_SYMBOL
                && ".".equals(tokens.get(idx + 1).text)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不允许访问带模式名的表: " + table);
        }
        if (!ALLOWED_TABLE.matcher(table).matches()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "仅允许访问 RPT_ 开头的业务表，禁止访问 " + table);
        }
    }

    private int skipParenthesized(List<Token> tokens, int openIdx) {
        int depth = 0;
        for (int i = openIdx; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.kind == TK_SYMBOL && "(".equals(t.text)) depth++;
            else if (t.kind == TK_SYMBOL && ")".equals(t.text)) {
                depth--;
                if (depth == 0) return i + 1;
            }
        }
        throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 括号不匹配");
    }

    private boolean containsWord(List<Token> tokens, String word) {
        for (Token t : tokens) {
            if (t.kind == TK_WORD && word.equals(t.text)) return true;
        }
        return false;
    }

    /** 词法切分：剔除字符串字面量内容，拒绝注释/分号/变量，其余转为大写标识符或符号 */
    private List<Token> tokenize(String sql) {
        List<Token> tokens = new ArrayList<>();
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '\'' || c == '"') {
                char quote = c;
                i++;
                boolean closed = false;
                while (i < n) {
                    char ch = sql.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        i += 2;
                        continue;
                    }
                    if (ch == quote) {
                        if (i + 1 < n && sql.charAt(i + 1) == quote) {
                            i += 2;
                            continue;
                        }
                        i++;
                        closed = true;
                        break;
                    }
                    i++;
                }
                if (!closed) throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 存在未闭合的字符串");
                tokens.add(new Token(TK_LITERAL, ""));
                continue;
            }
            if (c == '`') {
                int end = sql.indexOf('`', i + 1);
                if (end < 0) throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 存在未闭合的标识符");
                tokens.add(new Token(TK_WORD, sql.substring(i + 1, end).trim().toUpperCase(Locale.ROOT)));
                i = end + 1;
                continue;
            }
            if ((c == '-' && i + 1 < n && sql.charAt(i + 1) == '-') || c == '#'
                    || (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*')) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 不允许包含注释");
            }
            if (c == ';') {
                throw new BusinessException(ResultCode.PARAM_ERROR, "仅支持执行单条 SQL");
            }
            if (c == '@') {
                throw new BusinessException(ResultCode.PARAM_ERROR, "SQL 不允许使用变量");
            }
            if (Character.isLetter(c) || c == '_' || c == '$') {
                int start = i;
                i++;
                while (i < n && (Character.isLetterOrDigit(sql.charAt(i)) || sql.charAt(i) == '_'
                        || sql.charAt(i) == '$')) {
                    i++;
                }
                tokens.add(new Token(TK_WORD, sql.substring(start, i).toUpperCase(Locale.ROOT)));
                continue;
            }
            if (Character.isDigit(c)) {
                i++;
                while (i < n && (Character.isDigit(sql.charAt(i)) || sql.charAt(i) == '.')) i++;
                tokens.add(new Token(TK_NUMBER, "0"));
                continue;
            }
            if (c == '?') {
                tokens.add(new Token(TK_PARAM, "?"));
                i++;
                continue;
            }
            tokens.add(new Token(TK_SYMBOL, String.valueOf(c)));
            i++;
        }
        return tokens;
    }

    private static final class Token {
        private final int kind;
        private final String text;

        private Token(int kind, String text) {
            this.kind = kind;
            this.text = text;
        }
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
