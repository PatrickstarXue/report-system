package com.bank.report.system.monitor.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 报送差错明细（登记-指派-处理-关闭闭环） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_REPORT_ERROR")
public class ReportError extends BaseEntity {

    private static final long serialVersionUID = 1L;

    private String errorNo;
    private String moduleId;
    private String moduleName;
    private String modelId;
    private String modelName;
    private String period;
    private String dataId;
    private Integer rowNo;
    private String fieldCode;
    private String fieldName;
    /** DATA数据差错 / FORMAT格式差错 / LOGIC逻辑差错 / TIMELINESS时效差错 / OTHER其他 */
    private String errorType;
    private String errorLevel;
    private String errorDesc;
    /** MANUAL人工登记 / VALIDATION校验产生 / ALERT预警转办 */
    private String source;
    private String ruleId;
    /** OPEN待处理 / ASSIGNED已指派 / HANDLING处理中 / RESOLVED已处理 / CLOSED已关闭 */
    private String status;
    private String assigneeId;
    private String assigneeName;
    private String handleBy;
    private LocalDateTime handleTime;
    private String handleRemark;
    private String closeBy;
    private LocalDateTime closeTime;
}
