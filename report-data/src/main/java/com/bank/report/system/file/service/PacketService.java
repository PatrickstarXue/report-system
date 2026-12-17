package com.bank.report.system.file.service;

import com.bank.report.common.api.PageResult;
import com.bank.report.system.file.dto.PacketBatchDownloadRequest;
import com.bank.report.system.file.dto.PacketGenerateRequest;
import com.bank.report.system.file.dto.PacketGenerateResult;
import com.bank.report.system.file.dto.PacketQuery;
import com.bank.report.system.file.dto.PacketRowVO;

import java.util.List;

/** 报送报文管理：按期次查看解锁状态、生成报文、批量下载 */
public interface PacketService {

    PageResult<PacketRowVO> page(PacketQuery query);

    List<PacketGenerateResult> generate(PacketGenerateRequest request);

    /** 打包下载所选报文，返回 zip 字节 */
    byte[] batchDownload(PacketBatchDownloadRequest request);
}
