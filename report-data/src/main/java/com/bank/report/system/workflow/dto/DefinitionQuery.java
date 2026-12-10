package com.bank.report.system.workflow.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class DefinitionQuery implements Serializable {
    private static final long serialVersionUID = 1L;

    private String defCode;
    private String defName;
    private String status;
    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
