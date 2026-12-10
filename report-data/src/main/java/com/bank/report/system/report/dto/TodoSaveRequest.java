package com.bank.report.system.report.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 待办报表数据修改保存：按行 ID + LOAD_DT 更新 _R 表 */
@Data
public class TodoSaveRequest {
    private String modelId;
    private String period;
    /** 每行含 id（行主键）及要修改的业务字段 */
    private List<Map<String, Object>> rows = new ArrayList<>();

    public Map<String, Object> row(int i) {
        return rows == null || i >= rows.size() ? new LinkedHashMap<>() : rows.get(i);
    }
}
