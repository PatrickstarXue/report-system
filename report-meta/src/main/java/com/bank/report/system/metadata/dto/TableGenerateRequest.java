package com.bank.report.system.metadata.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class TableGenerateRequest {
    private String modelId;
    private String tableName;
    private String dataLayer;
    /** 模块英文简称，用于校验/派生表名与存储过程前缀（可空，空则从 tableName 推导） */
    private String shortName;
    private List<ColumnDef> columns;
    /** 数据加工存储过程写死的样例行（每行 key=字段名 value=样例值）；为空时按字段类型生成占位值 */
    private List<Map<String, Object>> sampleRows;

    @Data
    public static class ColumnDef {
        private String fieldCode;
        private String dataType;
        private Integer dataLength;
        /** 小数位，仅 DECIMAL 有效，默认 2 */
        private Integer decimalScale;
        private Integer nullable;
        private Integer primaryKey;
    }
}
