package com.bank.report.system.workflow.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 待办 / 已办列表视图：在任务基础上补充报表名称、机构、期数等报送要素。
 */
@Data
public class WorkflowTaskVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    private String instanceId;
    private String nodeId;
    private String nodeCode;
    private String nodeName;
    private String assigneeId;
    private String assigneeName;
    private String status;
    private String opinion;
    private LocalDateTime createTime;
    private LocalDateTime approveTime;
    private Integer sortNo;

    /** 报表（模型）要素 */
    private String modelId;
    private String modelName;
    /** 8 位期次 YYYYMMDD */
    private String period;
    private String moduleId;
    /** 校验状态：NOT_CHECKED未校验 / PASSED校验通过 / FAILED校验未通过 */
    private String validationStatus;

    /** 报送机构 */
    private String orgId;
    private String orgName;

    /** 流程标题（非报表类流程兜底展示） */
    private String instanceTitle;
    private String instanceStatus;

    /** 是否允许删除当期数据报送待办（经办节点 + 待处理） */
    private boolean canDelete;

    /** 是否允许撤回（我已通过本节点，且下一节点尚未通过） */
    private boolean canWithdraw;
}
