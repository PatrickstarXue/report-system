package com.bank.report.system.report.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class InitialCompareVO {
    private String modelId;
    private String modelName;
    private String period;
    private int initialCount;
    private int reportCount;
    private boolean offline;
    private String message;
    private List<DiffRow> rows = new ArrayList<>();

    @Data
    public static class DiffRow {
        /** MODIFIED 修改 / ADDED 报送新增 / DELETED 报送删除 */
        private String type;
        private String label;
        private List<FieldDiff> fields = new ArrayList<>();
    }

    @Data
    public static class FieldDiff {
        private String code;
        private String name;
        private Object initialValue;
        private Object reportValue;
    }
}
