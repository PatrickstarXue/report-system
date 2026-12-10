package com.bank.report.system.validation.dto;

import lombok.Data;

@Data
public class ResultQuery {

    private String taskId;
    private String batchId;
    private String moduleId;
    /** 期次 YYYYMMDD：按「报表 + 期次」查看校验结果 */
    private String period;
    /** 报表模型ID，为空表示当前模块全部报表 */
    private String modelId;
    private String dataId;
    private String level;
    /** 处理状态（打标）：OPEN / FIXED / IGNORED */
    private String status;
    /** 校验状态：PASSED 已通过 / FAILED 未通过 / NOT_CHECKED 未校验 */
    private String validationStatus;
    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
