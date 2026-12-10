package com.bank.report.system.report.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

@Data
public class BatchCreateRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    @NotBlank(message = "模块不能为空")
    private String moduleId;

    @NotBlank(message = "报送期次不能为空")
    private String period;

    private String remark;
}
