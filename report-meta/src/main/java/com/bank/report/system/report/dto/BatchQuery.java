package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class BatchQuery implements Serializable {
    private static final long serialVersionUID = 1L;

    private String moduleId;
    private String period;
    private String status;
    private Integer pageNum = 1;
    private Integer pageSize = 20;
}
