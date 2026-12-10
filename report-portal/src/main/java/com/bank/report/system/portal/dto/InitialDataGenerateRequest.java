package com.bank.report.system.portal.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 按元数据生成初始填报数据
 */
@Data
public class InitialDataGenerateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String batchId;
    private String moduleId;
    private String modelId;

    /** 生成行数，默认 10，最大 1000 */
    private Integer rows = 10;
}
