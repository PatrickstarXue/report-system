package com.bank.report.sys.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 数据字典按列筛选 / 排序的公共解析与 SQL 片段拼接。
 * 列名一律走调用方提供的白名单，取值全部参数绑定，排序方向只接受 ASC / DESC。
 */
final class DictQuerySupport {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int IN_CHUNK = 500;
    static final int MAX_VALUES = 2000;

    static final class Filter {
        final String field;
        final List<String> values;

        Filter(String field, List<String> values) {
            this.field = field;
            this.values = values;
        }
    }

    private DictQuerySupport() {}

    /** 解析 filters JSON：[{"field":"X","values":["a","b"]}]；非法结构、非白名单字段直接忽略 */
    static List<Filter> parseFilters(String json, Set<String> allowed) {
        if (!StringUtils.hasText(json)) return Collections.emptyList();
        try {
            List<?> raw = MAPPER.readValue(json, List.class);
            List<Filter> out = new ArrayList<>();
            for (Object o : raw) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) o;
                Object f = m.get("field");
                Object v = m.get("values");
                if (f == null || !(v instanceof List)) continue;
                String field = String.valueOf(f).trim().toUpperCase(Locale.ROOT);
                if (!allowed.contains(field)) continue;
                List<String> vals = new ArrayList<>();
                for (Object x : (List<?>) v) vals.add(x == null ? "" : String.valueOf(x));
                if (!vals.isEmpty()) out.add(new Filter(field, vals));
            }
            return out;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    static String allowedColumn(String field, Set<String> allowed) {
        if (!StringUtils.hasText(field)) return null;
        String f = field.trim().toUpperCase(Locale.ROOT);
        return allowed.contains(f) ? f : null;
    }

    /** 追加列值筛选条件：空字符串按空值处理（达梦空串等同 NULL）；大批量取值分段 IN */
    static void appendColumnFilter(StringBuilder where, List<Object> args, Filter f) {
        List<String> nonEmpty = new ArrayList<>();
        boolean hasEmpty = false;
        for (String v : f.values) {
            if (v == null || v.isEmpty()) hasEmpty = true;
            else nonEmpty.add(v);
        }
        where.append(" AND (");
        boolean any = false;
        if (hasEmpty) {
            where.append(f.field).append(" IS NULL");
            any = true;
        }
        for (int i = 0; i < nonEmpty.size(); i += IN_CHUNK) {
            List<String> chunk = nonEmpty.subList(i, Math.min(i + IN_CHUNK, nonEmpty.size()));
            if (any) where.append(" OR ");
            where.append(f.field).append(" IN (");
            for (int j = 0; j < chunk.size(); j++) {
                if (j > 0) where.append(",");
                where.append("?");
                args.add(chunk.get(j));
            }
            where.append(")");
            any = true;
        }
        if (!any) where.append("1=0");
        where.append(")");
    }

    /** 排序片段：非法字段或方向回退默认排序；空值始终排在最后 */
    static String orderClause(String field, String orderDir, Set<String> allowed, String defaultValue) {
        String f = allowedColumn(field, allowed);
        String d = orderDir == null ? "" : orderDir.trim().toUpperCase(Locale.ROOT);
        if (f == null || (!"ASC".equals(d) && !"DESC".equals(d))) return defaultValue;
        return " ORDER BY CASE WHEN " + f + " IS NULL THEN 1 ELSE 0 END, " + f + " " + d + ", ID";
    }

    /** 结果去空值折叠、去重并截断；空值统一用空串放末尾 */
    static List<String> normalizeValues(List<String> rows) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        boolean blank = false;
        for (String v : rows) {
            if (v == null || v.isEmpty()) blank = true;
            else set.add(v);
        }
        List<String> out = new ArrayList<>(set);
        if (out.size() > MAX_VALUES) out = new ArrayList<>(out.subList(0, MAX_VALUES));
        if (blank) out.add("");
        return out;
    }
}
