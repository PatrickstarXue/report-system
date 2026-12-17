package com.bank.report.system.file.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 报文列表行：一期一行，汇总解锁状态与已生成报文信息 */
@Data
public class PacketRowVO {

    /** 期次 YYYYMMDD */
    private String period;
    /** 报文格式编码，如 FAL/CWD/CRD/EABS */
    private String formatCode;
    /** 报文格式说明，如 XML · FAL 报文 */
    private String formatName;
    /** 文件扩展名 */
    private String ext;

    /** 是否已解锁（当期事项流程全部审批通过） */
    private Boolean unlocked;
    /** 未解锁原因 */
    private String lockReason;

    /** 是否已生成报文 */
    private Boolean generated;
    /** 行状态：GENERATED 已生成 / READY 可生成 / LOCKED 未解锁 */
    private String status;

    /** 报文文件记录 ID（已生成时有值） */
    private String id;
    /** 报文文件名 */
    private String originName;
    /** 文件大小 */
    private Long fileSize;
    /** 展示用：1.2 MB */
    private String sizeText;
    /** 生成人 */
    private String generateName;
    /** 生成时间 */
    private LocalDateTime generateTime;
    /** 下载次数 */
    private Integer downloadCnt;
    /** 报文说明（记录条数等） */
    private String remark;
}
