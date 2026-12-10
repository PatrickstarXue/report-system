package com.bank.report.system.workflow.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class TaskQuery implements Serializable {
    private static final long serialVersionUID = 1L;

    /** PENDING / APPROVED / REJECTED / SKIPPED；为空表示已办（非待处理） */
    private String status;
    private String nodeName;

    /** 报送模块ID，用于模块工作区待办过滤 */
    private String moduleId;

    /** 环节：OPERATE 数据经办（首节点）/ REVIEW 数据审核（后续审批节点） */
    private String stage;

    /** 报表名称（模糊匹配） */
    private String modelName;

    /** 期数范围，8 位 YYYYMMDD */
    private String periodStart;
    private String periodEnd;

    /** 机构 */
    private String orgName;

    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
