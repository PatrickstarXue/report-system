package com.bank.report.system.file.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 文件列表展示对象（字段与库内一致，前端可直接用） */
@Data
public class FileMetaVO {

    private String id;
    private String moduleId;
    private String moduleCode;
    private String moduleName;
    private String period;
    private String fileType;
    private String originName;
    private String fileFormat;
    private Long fileSize;
    /** 展示用：1.2 MB */
    private String sizeText;
    private String sm3;
    private String status;
    private String remark;
    private String uploadName;
    private LocalDateTime uploadTime;
    private Integer downloadCnt;
}
