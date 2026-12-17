package com.bank.report.system.file.dto;

import lombok.Data;

import java.util.List;

/** 生成报文请求，支持一次生成多个期次 */
@Data
public class PacketGenerateRequest {

    private String moduleId;
    private List<String> periods;
}
