package com.bank.report.system.file.dto;

import lombok.Data;

import java.util.List;

/** 批量下载报文请求 */
@Data
public class PacketBatchDownloadRequest {

    private String moduleId;
    private List<String> ids;
}
