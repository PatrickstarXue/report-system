package com.bank.report.system.report.util;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 动态报表表结构读取：_L / _R 列名以物理表为准，避免元数据与实际列不一致 */
public final class ReportTableUtil {

    private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,62}$");

    private ReportTableUtil() {}

    public static List<String> columns(JdbcTemplate jdbc, String table) {
        if (table == null || !SAFE_IDENT.matcher(table).matches()) {
            throw new IllegalArgumentException("非法表名: " + table);
        }
        return jdbc.query("SELECT * FROM " + table + " WHERE 1=0", (ResultSetExtractor<List<String>>) rs -> {
            List<String> cols = new ArrayList<>();
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                cols.add(md.getColumnLabel(i).toUpperCase());
            }
            return cols;
        });
    }
}
