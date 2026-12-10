package com.bank.report.ai.service;

import com.bank.report.ai.dto.SceneResultVO;

import java.util.List;
import java.util.Map;

/**
 * 新规变更拆解（M5）。
 *
 * 输入发文/填报说明节选 + 目标模块，模型逐条列出需变更项，
 * 结果落 SYS_AI_CHANGE_PLAN（STATUS=PENDING），**必须人工确认**，
 * AI 不修改任何元数据表。
 */
public interface ChangePlanService {

    /** 模块列表（供选择拆解范围） */
    List<Map<String, Object>> modules();

    /** 变更清单（按模块/状态筛选） */
    List<Map<String, Object>> plans(String moduleId, String status);

    /** 拆解并生成变更清单 */
    SceneResultVO analyze(String moduleId, String document);

    /** 人工确认/驳回一条变更项 */
    void confirm(String planId, String status);
}
