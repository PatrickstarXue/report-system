package com.bank.report.ai.dto;

import lombok.Data;

/**
 * 通用场景结果（校验归因 / 审批预审 / 知识问答 / 新规拆解）。
 *
 * 与简报一样，结果缓存到 SYS_AI_INSIGHT，bizId 由各场景自行定义。
 */
@Data
public class SceneResultVO {

    /** 是否已有结果 */
    private boolean exists;
    /** true 表示本次返回的是缓存，未调用模型 */
    private boolean cached;

    private String scene;
    private String bizId;

    /** 模型输出正文（Markdown） */
    private String content;
    private String model;
    private Long latencyMs;
    private Integer promptTokens;
    private Integer completionTokens;

    private String generateTime;
    private String generateBy;
    private String errorMessage;

    /** 场景附带的数据摘要，例如「共 5 条规则未通过、32 条明细」 */
    private String summary;

    /** 场景附带明细行（例如未通过规则列表、检索到的资料片段、变更清单） */
    private Object detail;
}
