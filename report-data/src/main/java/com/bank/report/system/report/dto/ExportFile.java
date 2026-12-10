package com.bank.report.system.report.dto;

import lombok.Data;

import java.io.Serializable;

/** 下载文件（Excel/压缩包） */
@Data
public class ExportFile implements Serializable {
    private static final long serialVersionUID = 1L;

    private String fileName;
    private String contentType;
    private byte[] content;

    public ExportFile() {
    }

    public ExportFile(String fileName, String contentType, byte[] content) {
        this.fileName = fileName;
        this.contentType = contentType;
        this.content = content;
    }
}
