package com.bank.report.system.report.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class DataSaveRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "批次不能为空")
    private String batchId;

    @NotBlank(message = "模型不能为空")
    private String modelId;

    /** 为空表示新增，非空表示更新 */
    private String dataId;

    /** 字段名 -> 值 */
    private Map<String, Object> data = new LinkedHashMap<>();
}
