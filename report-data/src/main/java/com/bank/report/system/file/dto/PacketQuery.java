package com.bank.report.system.file.dto;

import lombok.Data;

/** 报文列表查询条件 */
@Data
public class PacketQuery {

    private String moduleId;
    /** 期次 YYYYMMDD，可为空 */
    private String period;
    /** 状态：GENERATED / READY / LOCKED，可为空 */
    private String status;

    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
