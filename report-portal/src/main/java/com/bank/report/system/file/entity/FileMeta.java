package com.bank.report.system.file.entity;

import com.bank.report.common.api.model.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 报送文件元数据。文件实体存本地磁盘，本表只存相对路径与 SM3 摘要。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("SYS_FILE_META")
public class FileMeta extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 所属报送模块 ID */
    private String moduleId;

    /** 模块英文简称，便于按模块检索 */
    private String moduleCode;

    /** 期次 YYYYMMDD */
    private String period;

    /** 文件类型：REPORT 申报文件 / ATTACH 附件 / PROOF 凭证 / OTHER 其他 */
    private String fileType;

    /** 存储文件名（落盘名，含时间戳，避免重名覆盖） */
    private String fileName;

    /** 用户上传时的原始文件名 */
    private String originName;

    /** 扩展名，小写不带点 */
    private String fileFormat;

    /** 相对存储路径，不含根目录 */
    private String filePath;

    /** 字节数 */
    private Long fileSize;

    /** 国密 SM3 摘要（十六进制小写） */
    private String sm3;

    /** UPLOADED 已上传 / VERIFIED 已校验 / INVALID 校验不通过 */
    private String status;

    private String remark;

    private String uploadBy;

    private String uploadName;

    private LocalDateTime uploadTime;

    /** 下载次数，用于审计留痕 */
    private Integer downloadCnt;
}
