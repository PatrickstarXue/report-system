package com.bank.report.system.file.dto;

import lombok.Data;

/** 文件列表查询条件 */
@Data
public class FileQuery {

    private String moduleId;
    /** 期次 YYYYMMDD，可为空 */
    private String period;
    /** 文件类型，可为空 */
    private String fileType;
    /** 文件名模糊匹配 */
    private String keyword;

    private Integer pageNum = 1;
    private Integer pageSize = 10;
}
