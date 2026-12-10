package com.bank.report.system.report.gateway;

/**
 * 文件网关：由文件与报文管理服务实现，默认空实现
 */
public interface FileGateway {

    /** 生成报文文件，返回文件路径；默认返回 null 表示暂不生成 */
    String generate(String batchId, String format);
}
