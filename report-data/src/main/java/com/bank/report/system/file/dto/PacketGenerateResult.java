package com.bank.report.system.file.dto;

import lombok.Data;

/** 单个期次报文生成结果 */
@Data
public class PacketGenerateResult {

    private String period;
    private boolean success;
    private String message;
    private String fileName;
    /** 报文记录条数 */
    private Integer recordCount;
}
