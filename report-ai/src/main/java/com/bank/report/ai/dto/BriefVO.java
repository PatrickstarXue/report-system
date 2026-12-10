package com.bank.report.ai.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/** 报送简报（AI 生成 + 落库缓存） */
@Data
public class BriefVO {

    /** 是否已有简报内容（首次进入页面还没有生成过时为 false） */
    private boolean exists;

    /** 简报正文 */
    private String content;

    private String model;
    private Long latencyMs;
    private Integer promptTokens;
    private Integer completionTokens;

    /** 缓存业务键：scene=brief，bizId=生成日期 YYYYMMDD */
    private String bizId;
    /** 生成时间 */
    private String generateTime;
    /** 生成人 */
    private String generateBy;
    /** true 表示本次返回的是缓存，没有重新调用模型 */
    private boolean cached;

    private String errorMessage;

    private Stats stats = new Stats();
    private List<BriefModuleVO> modules = new ArrayList<>();

    @Data
    public static class Stats {
        private int moduleCount;
        private int modelCount;
        private int completedModules;
        private int activeModules;
        private int notStartedModules;
        private int validationFailedCount;
        private int pendingTaskCount;
        private int overdueTaskCount;
        private int failedModelCount;
    }
}
