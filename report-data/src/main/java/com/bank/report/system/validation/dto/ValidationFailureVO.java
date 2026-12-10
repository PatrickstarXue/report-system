package com.bank.report.system.validation.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 校验不通过明细：某条校验结果对应的全部不通过记录（数据行）。
 *
 * 规则口径为「满足表达式即校验不通过」，因此每条规则的不通过记录可直接
 * 由 SYS_VALIDATION_RESULT 的 DATA_ID 定位到 RPT_* 业务表中的具体行。
 */
@Data
public class ValidationFailureVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String resultId;
    private String modelId;
    private String modelName;
    private String tableName;
    /** 8 位期次 YYYYMMDD */
    private String period;
    /** 数据日期 yyyy-MM-dd（对应 LOAD_DT） */
    private String dataDate;
    private String ruleCode;
    private String ruleName;
    private String ruleLevel;
    private String ruleVersion;
    private String errorLevel;
    private String errorMsg;
    private String suggestion;
    private String fieldCode;
    /** 校验状态：FAILED 未通过 / PASSED 已通过 / NOT_CHECKED 未校验 */
    private String validationStatus;
    /** 当前登录人是否可修改/删除不通过记录（超管或表级填报权限） */
    private boolean canEdit = false;
    /** 不通过记录条数 */
    private Long total = 0L;
    private List<Column> columns = new ArrayList<>();
    private List<Map<String, Object>> rows = new ArrayList<>();
    /** 业务库（GBase）不可达时为 true */
    private boolean offline = false;
    private String message;

    @Data
    public static class Column implements Serializable {
        private static final long serialVersionUID = 1L;
        private String code;
        private String name;
        private String dataType;

        public Column() {
        }

        public Column(String code, String name, String dataType) {
            this.code = code;
            this.name = name;
            this.dataType = dataType;
        }
    }

    public void addRow(Map<String, Object> row) {
        if (rows == null) rows = new ArrayList<>();
        rows.add(new LinkedHashMap<>(row));
    }
}
