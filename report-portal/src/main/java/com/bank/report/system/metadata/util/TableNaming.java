package com.bank.report.system.metadata.util;

import java.util.regex.Pattern;

/**
 * 业务库双表命名规则（GBase）：
 * - 元数据 MODEL.TABLE_NAME 存"基表名"，如 RPT_FAL_Z01_BASE（前缀=模块英文简称 SHORT_NAME）
 * - REPORT 业务操作表 = 基表名 + _R（用户填报/修改/加工产出）
 * - LOAD 跑批表      = 基表名 + _L（跑批装载的当期原始数据）
 * - 数据加工存储过程 = PROC_ + 基表名去掉 RPT_ 前缀，如 PROC_FAL_Z01_BASE
 * - 两表均保留 LOAD_DT（数据日期）普通字段，不建分区；过程入参 p_load_dt，按日期先删后插，幂等覆盖
 */
public final class TableNaming {
    private static final Pattern BASE_SUFFIX = Pattern.compile("_(R|L)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RPT_PREFIX = Pattern.compile("^RPT_", Pattern.CASE_INSENSITIVE);

    private TableNaming() {}

    public static String reportTable(String baseTable) {
        return strip(baseTable) + "_R";
    }

    public static String loadTable(String baseTable) {
        return strip(baseTable) + "_L";
    }

    /** 数据加工存储过程：RPT_FAL_Z01_BASE → PROC_FAL_Z01_BASE */
    public static String processProcedure(String baseTable) {
        String base = strip(baseTable);
        return "PROC_" + RPT_PREFIX.matcher(base).replaceAll("");
    }

    /** @deprecated 兼容旧调用，等价于 processProcedure */
    public static String loadProcedure(String baseTable) {
        return processProcedure(baseTable);
    }

    /** 去掉可能已有的 _R/_L 后缀，得到基表名（幂等） */
    public static String strip(String table) {
        if (table == null) return "";
        return BASE_SUFFIX.matcher(table.trim()).replaceAll("");
    }
}
