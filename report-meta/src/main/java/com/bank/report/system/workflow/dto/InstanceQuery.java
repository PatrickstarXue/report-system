package com.bank.report.system.workflow.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class InstanceQuery implements Serializable {
    private static final long serialVersionUID = 1L;

    private String bizId;
    private String bizType;
    private String status;
    /** 只看我发起的，传 true */
    private Boolean mine;
    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
