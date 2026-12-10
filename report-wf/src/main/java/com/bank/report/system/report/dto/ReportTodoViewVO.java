package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 待办中直接查看报表数据（按期次）。
 * 业务表由存储过程按 LOAD_DT 产出、BATCH_ID 恒为空串，
 * 因此这里按 LOAD_DT = 期次 查询，不依赖批次。
 */
@Data
public class ReportTodoViewVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String modelId;
    private String modelName;
    /** 8 位期次 YYYYMMDD */
    private String period;
    /** 换算后的数据日期 yyyy-MM-dd（对应 LOAD_DT） */
    private String dataDate;
    private List<Column> columns = new ArrayList<>();
    private List<Map<String, Object>> rows = new ArrayList<>();
    private Long total = 0L;
    /** 业务库（GBase）不可达时为 true，前端展示友好提示而非报错 */
    private boolean offline = false;
    /** 当前用户是否可修改报表数据（超管 / 表级填报权限） */
    private boolean canEdit = false;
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

    public static ReportTodoViewVO of(String modelId, String modelName, String period, String dataDate) {
        ReportTodoViewVO vo = new ReportTodoViewVO();
        vo.setModelId(modelId);
        vo.setModelName(modelName);
        vo.setPeriod(period);
        vo.setDataDate(dataDate);
        vo.setRows(new ArrayList<>());
        return vo;
    }

    public void addRow(Map<String, Object> row) {
        if (rows == null) rows = new ArrayList<>();
        rows.add(new LinkedHashMap<>(row));
    }
}
