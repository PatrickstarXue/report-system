package com.bank.report.ai.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** AI 能力状态，供前端判断是否可用以及当前用的是什么模型 */
@Data
public class AiStatusVO {

    private boolean enabled;
    /** 是否已配置 API Key */
    private boolean configured;
    private String provider;
    private String model;
    private String baseUrl;
    private String chatPath;
    /** 已内置提示词的场景 */
    private List<String> scenes = new ArrayList<>();
}
