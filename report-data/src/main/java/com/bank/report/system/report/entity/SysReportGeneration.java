package com.bank.report.system.report.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.bank.report.common.api.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 报表生成状态：按「报表模型 + 期次」唯一记录 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_REPORT_GENERATION")
public class SysReportGeneration extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String modelId;
    private String period;
    private LocalDate dataDate;
    private String status;

    @TableField("ROW_CNT")
    private Integer rowCount;

    private String message;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long costMs;
    private String operatorId;
    private String operatorName;
    /** 数据报送待办生成轮次：1=初报，>1=重报 */
    private Integer todoRound;
    /** 校验状态：NOT_CHECKED未校验 / PASSED校验通过 / FAILED校验未通过 */
    private String validationStatus;
}
