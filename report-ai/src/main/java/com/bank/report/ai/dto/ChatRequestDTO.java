package com.bank.report.ai.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

/** 通用对话请求（M0 验证与调试用） */
@Data
public class ChatRequestDTO {

    /** 场景编码，为空按 general 处理 */
    private String scene;

    @NotBlank(message = "提问内容不能为空")
    private String message;

    /** 可选：临时覆盖系统提示词 */
    private String systemPrompt;
}
