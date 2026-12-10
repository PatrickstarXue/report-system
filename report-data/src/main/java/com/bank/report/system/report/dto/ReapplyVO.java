package com.bank.report.system.report.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReapplyVO {
    private String instanceId;
    private String taskId;
    private String modelId;
    private String modelName;
    private String orgId;
    private String orgName;
    private String period;
    /** INITIAL 初报 / REPEAT 重报 */
    private String reportType;
    private Integer todoRound;
    private String status;
    private LocalDateTime createTime;
}
